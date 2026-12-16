package com.linkdrop.app.data.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.linkdrop.app.data.db.DownloadDao
import com.linkdrop.app.data.db.DownloadEntity
import com.linkdrop.app.data.prefs.AppPreferences
import com.linkdrop.app.domain.QueueScheduler
import com.linkdrop.app.domain.QueueSnapshotItem
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.MediaMetadata
import com.linkdrop.app.engine.HybridDownloadEngine
import com.linkdrop.app.engine.LinkPreviewFetcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class DownloadQueueManager(
    context: Context,
    private val dao: DownloadDao,
    private val preferences: AppPreferences,
    private val hybridEngine: HybridDownloadEngine,
    private val linkPreviewFetcher: LinkPreviewFetcher
) {
    private val workManager = WorkManager.getInstance(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dispatchMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    fun enqueueUrls(
        urls: List<String>,
        options: DownloadOptions,
        startImmediately: Boolean = true,
        previewsByUrl: Map<String, MediaMetadata> = emptyMap()
    ): List<String> {
        val ids = mutableListOf<String>()
        val distinctUrls = urls.distinct()
        distinctUrls.forEach { _ -> ids += UUID.randomUUID().toString() }

        scope.launch {
            val settings = preferences.currentSettings()
            distinctUrls.forEachIndexed { idx, url ->
                val id = ids[idx]
                val platform = UrlParser.detectPlatform(url)
                val meta = previewsByUrl[url] ?: linkPreviewFetcher.getCached(url)
                val initialTitle = meta?.title?.takeIf { it.isNotBlank() }
                    ?: "${platform.displayName} · ${url.substringAfter("://").take(42)}"
                val entity = DownloadEntity(
                    id = id,
                    url = url,
                    platform = platform.name,
                    title = initialTitle,
                    mode = options.mode.name,
                    optionsJson = json.encodeToString(options),
                    status = DownloadStatus.WAITING.name,
                    progress = 0f,
                    statusDetail = "Aguardando na fila...",
                    thumbnailUrl = meta?.thumbnailUrl,
                    workId = id
                )
                dao.upsert(entity)
                if (meta == null || meta.thumbnailUrl.isNullOrBlank()) {
                    scope.launch {
                        val fetched = runCatching { linkPreviewFetcher.fetchFastPreview(url) }.getOrNull()
                        if (fetched != null) {
                            dao.updateMetadata(id, fetched.title, fetched.thumbnailUrl)
                        }
                    }
                }
            }

            if (startImmediately) {
                preferences.setQueuePaused(false)
                dispatchAvailableSlots()
            } else if (settings.wifiOnlyQueue) {
                preferences.setQueuePaused(false)
                dispatchAvailableSlots()
            } else {
                val activeCount = dao.getAllOnce().count {
                    runCatching { DownloadStatus.valueOf(it.status).isActive }.getOrDefault(false)
                }
                if (activeCount == 0) {
                    preferences.setQueuePaused(true)
                }
            }
        }
        return ids
    }

    fun startQueue() {
        scope.launch {
            preferences.setQueuePaused(false)
            dao.markPausedAsWaiting()
            dispatchAvailableSlots()
        }
    }

    fun pauseAll() {
        scope.launch {
            preferences.setQueuePaused(true)
            val all = dao.getAllOnce()
            all.filter {
                runCatching { DownloadStatus.valueOf(it.status).isActive }.getOrDefault(false)
            }.forEach { active ->
                hybridEngine.cancel(active.id)
                workManager.cancelUniqueWork(uniqueWorkName(active.id))
            }
            dao.markActiveAsPaused()
        }
    }

    fun retryAllFailed() {
        scope.launch {
            preferences.setQueuePaused(false)
            dao.retryAllFailedAsWaiting()
            dispatchAvailableSlots()
        }
    }

    fun prioritize(id: String) {
        scope.launch {
            val nextPriority = dao.getMaxPriority() + 1
            dao.updatePriority(id, nextPriority)
        }
    }

    fun pause(id: String) {
        scope.launch {
            val current = dao.getById(id) ?: return@launch
            dao.upsert(
                current.copy(
                    status = DownloadStatus.PAUSED.name,
                    statusDetail = "Pausado",
                    updatedAt = System.currentTimeMillis()
                )
            )
            hybridEngine.cancel(id)
            workManager.cancelUniqueWork(uniqueWorkName(id))
            dispatchAvailableSlots()
        }
    }

    fun cancel(id: String) {
        scope.launch {
            hybridEngine.cancel(id)
            workManager.cancelUniqueWork(uniqueWorkName(id))
            dao.markFailed(
                id = id,
                status = DownloadStatus.CANCELLED.name,
                errorMessage = "Cancelado pelo usuário",
                detail = "Cancelado"
            )
            dispatchAvailableSlots()
        }
    }

    fun retry(id: String) {
        scope.launch {
            val current = dao.getById(id) ?: return@launch
            preferences.setQueuePaused(false)
            dao.upsert(
                current.copy(
                    status = DownloadStatus.WAITING.name,
                    progress = 0f,
                    statusDetail = "Aguardando na fila...",
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            dispatchAvailableSlots()
        }
    }

    fun delete(id: String) {
        scope.launch {
            hybridEngine.cancel(id)
            workManager.cancelUniqueWork(uniqueWorkName(id))
            dao.deleteById(id)
            dispatchAvailableSlots()
        }
    }

    fun clearFinished() {
        scope.launch {
            dao.clearFinished()
        }
    }

    fun onWorkerFinished() {
        scope.launch {
            dispatchAvailableSlots()
        }
    }

    suspend fun dispatchAvailableSlots() {
        dispatchMutex.withLock {
            val settings = preferences.currentSettings()
            val all = dao.getAllOnce()
            val snapshots = all.map {
                QueueSnapshotItem(
                    id = it.id,
                    status = runCatching { DownloadStatus.valueOf(it.status) }.getOrDefault(DownloadStatus.WAITING),
                    priority = it.priority,
                    createdAt = it.createdAt
                )
            }
            val nextIds = QueueScheduler.selectNextToStart(
                items = snapshots,
                maxConcurrent = settings.maxConcurrentDownloads,
                isQueuePaused = settings.isQueuePaused
            )
            nextIds.forEach { id ->
                dao.updateProgress(
                    id = id,
                    status = DownloadStatus.QUEUED.name,
                    progress = 0f,
                    detail = if (settings.wifiOnlyQueue) "Aguardando Wi-Fi..." else "Iniciando..."
                )
                scheduleWork(id, wifiOnly = settings.wifiOnlyQueue)
            }
        }
    }

    private fun scheduleWork(downloadId: String, wifiOnly: Boolean) {
        val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(DownloadWorker.KEY_DOWNLOAD_ID to downloadId))
            .addTag("linkdrop_download")
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(downloadId),
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    private fun uniqueWorkName(id: String): String = "download_$id"
}