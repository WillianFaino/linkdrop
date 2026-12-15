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
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.engine.HybridDownloadEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

class DownloadQueueManager(
    context: Context,
    private val dao: DownloadDao,
    private val hybridEngine: HybridDownloadEngine
) {
    private val workManager = WorkManager.getInstance(context.applicationContext)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }

    fun enqueueUrls(urls: List<String>, options: DownloadOptions): List<String> {
        val ids = mutableListOf<String>()
        urls.distinct().forEach { url ->
            val id = UUID.randomUUID().toString()
            ids += id
            val platform = UrlParser.detectPlatform(url)
            val entity = DownloadEntity(
                id = id,
                url = url,
                platform = platform.name,
                title = "${platform.displayName} · ${url.substringAfter("://").take(42)}",
                mode = options.mode.name,
                optionsJson = json.encodeToString(options),
                status = DownloadStatus.QUEUED.name,
                progress = 0f,
                statusDetail = "Na fila...",
                workId = id
            )
            scope.launch {
                dao.upsert(entity)
                scheduleWork(id)
            }
        }
        return ids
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
        }
    }

    fun retry(id: String) {
        scope.launch {
            val current = dao.getById(id) ?: return@launch
            dao.upsert(
                current.copy(
                    status = DownloadStatus.QUEUED.name,
                    progress = 0f,
                    statusDetail = "Reenfileirado...",
                    errorMessage = null,
                    updatedAt = System.currentTimeMillis()
                )
            )
            scheduleWork(id)
        }
    }

    fun delete(id: String) {
        scope.launch {
            hybridEngine.cancel(id)
            workManager.cancelUniqueWork(uniqueWorkName(id))
            dao.deleteById(id)
        }
    }

    fun clearFinished() {
        scope.launch {
            dao.clearFinished()
        }
    }

    private fun scheduleWork(downloadId: String) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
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