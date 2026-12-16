package com.linkdrop.app.data.worker

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.DownloadStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun doWork(): Result {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return Result.failure()
        val app = applicationContext as LinkDropApplication
        val dao = app.database.downloadDao()
        val entity = dao.getById(downloadId) ?: return Result.failure()

        val options = runCatching {
            json.decodeFromString<DownloadOptions>(entity.optionsJson)
        }.getOrDefault(DownloadOptions())

        val stagingDir = File(app.cacheDir, "staging/$downloadId").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val notificationId = downloadId.hashCode()
        setForeground(createForegroundInfo(notificationId, entity.title, 0, "Preparando download..."))
        val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        return try {
            dao.updateProgress(
                id = downloadId,
                status = DownloadStatus.EXTRACTING.name,
                progress = 5f,
                detail = "Extraindo informações..."
            )

            if (entity.thumbnailUrl.isNullOrBlank()) {
                progressScope.launch {
                    val fetched = runCatching { app.linkPreviewFetcher.fetchFastPreview(entity.url) }.getOrNull()
                    if (fetched != null) {
                        dao.updateMetadata(downloadId, fetched.title, fetched.thumbnailUrl)
                    }
                }
            }

            val settings = app.preferences.currentSettings()
            var lastDbUpdate = 0L

            val resultFiles = app.hybridEngine.execute(
                url = entity.url,
                stagingDir = stagingDir,
                options = options,
                cookieFile = app.cookieStore.cookieFile,
                processId = downloadId
            ) { pct, line ->
                val now = System.currentTimeMillis()
                if (now - lastDbUpdate > 400L || pct >= 99f) {
                    lastDbUpdate = now
                    val status = if (pct >= 95f && options.mode.name == "GIF") {
                        DownloadStatus.CONVERTING.name
                    } else {
                        DownloadStatus.DOWNLOADING.name
                    }
                    val cleanDetail = line.take(80).ifBlank { "Baixando ${pct.toInt()}%" }
                    setForegroundAsync(createForegroundInfo(notificationId, entity.title, pct.toInt(), cleanDetail))
                    progressScope.launch {
                        dao.updateProgress(
                            id = downloadId,
                            status = status,
                            progress = pct,
                            detail = cleanDetail
                        )
                    }
                }
            }

            val savedUris = mutableListOf<String>()
            var primaryMime = ""
            resultFiles.forEachIndexed { idx, item ->
                val saved = app.mediaStoreSaver.saveToGallery(
                    sourceFile = item.file,
                    type = item.type,
                    rootFolderName = settings.rootFolderName
                )
                savedUris += saved.uri.toString()
                if (idx == 0) primaryMime = saved.mimeType
            }

            val finalDetail = if (savedUris.size > 1) {
                "${savedUris.size} itens salvos em ${settings.rootFolderName}"
            } else {
                "Salvo em ${settings.rootFolderName}"
            }

            dao.markCompleted(
                id = downloadId,
                status = DownloadStatus.COMPLETED.name,
                detail = finalDetail,
                savedUrisJson = json.encodeToString(savedUris),
                mimeType = primaryMime
            )

            Result.success()
        } catch (ce: CancellationException) {
            app.hybridEngine.cancel(downloadId)
            val current = dao.getById(downloadId)
            if (current != null && current.status != DownloadStatus.PAUSED.name) {
                dao.markFailed(
                    id = downloadId,
                    status = DownloadStatus.CANCELLED.name,
                    errorMessage = "Cancelado pelo usuário",
                    detail = "Cancelado"
                )
            }
            Result.failure()
        } catch (e: Exception) {
            dao.markFailed(
                id = downloadId,
                status = DownloadStatus.FAILED.name,
                errorMessage = e.message ?: "Erro desconhecido ao baixar",
                detail = "Falha no download"
            )
            Result.failure()
        } finally {
            progressScope.cancel()
            stagingDir.deleteRecursively()
            app.queueManager.onWorkerFinished()
        }
    }

    private fun createForegroundInfo(
        notificationId: Int,
        title: String,
        progress: Int,
        detail: String
    ): ForegroundInfo {
        val notification: Notification = NotificationCompat.Builder(
            applicationContext,
            LinkDropApplication.CHANNEL_DOWNLOADS
        )
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title.take(40))
            .setContentText(detail)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
    }
}