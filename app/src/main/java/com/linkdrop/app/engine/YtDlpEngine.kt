package com.linkdrop.app.engine

import android.content.Context
import android.util.Log
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.MediaMetadata
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class YtDlpEngine(private val context: Context) {

    private val initMutex = Mutex()
    @Volatile
    private var initialized = false
    @Volatile
    private var aria2cAvailable = false

    suspend fun ensureInitialized() {
        if (initialized) return
        initMutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                YoutubeDL.getInstance().init(context.applicationContext)
                FFmpeg.getInstance().init(context.applicationContext)
                aria2cAvailable = runCatching {
                    Aria2c.getInstance().init(context.applicationContext)
                    true
                }.getOrDefault(false)
                initialized = true
            }
        }
    }

    suspend fun fetchMetadata(url: String, cookieFile: File?): MediaMetadata? {
        ensureInitialized()
        return withContext(Dispatchers.IO) {
            runCatching {
                val request = YoutubeDLRequest(url)
                request.addOption("--no-playlist")
                cookieFile?.takeIf { it.exists() && it.length() > 0L }?.let {
                    request.addOption("--cookies", it.absolutePath)
                }
                val info = YoutubeDL.getInstance().getInfo(request)
                val candidates = info.formats.orEmpty().map { f ->
                    PreviewFormatCandidate(
                        url = f.url,
                        ext = f.ext,
                        vcodec = f.vcodec,
                        acodec = f.acodec,
                        height = f.height,
                        httpHeaders = f.httpHeaders.orEmpty()
                    )
                }
                val selectedStream = LinkPreviewParser.selectPreviewFormat(
                    formats = candidates,
                    fallbackUrl = info.url,
                    fallbackHeaders = info.httpHeaders.orEmpty()
                )
                val durationSec = info.duration.takeIf { it > 0 }?.toLong()
                MediaMetadata(
                    title = info.title?.takeIf { it.isNotBlank() } ?: "Mídia",
                    uploader = info.uploader?.takeIf { it.isNotBlank() },
                    thumbnailUrl = LinkPreviewParser.normalizeUrl(info.thumbnail),
                    durationSeconds = durationSec,
                    previewStreamUrl = selectedStream?.first,
                    previewHttpHeaders = selectedStream?.second ?: emptyMap(),
                    mediaType = if (selectedStream != null || durationSec != null) MediaItemType.VIDEO else null
                )
            }.getOrNull()
        }
    }

    suspend fun download(
        url: String,
        outputDir: File,
        options: DownloadOptions,
        cookieFile: File?,
        processId: String,
        onProgress: (progressPercent: Float, statusLine: String) -> Unit
    ): List<File> {
        ensureInitialized()
        return withContext(Dispatchers.IO) {
            if (!outputDir.exists()) outputDir.mkdirs()

            val request = YtDlpCommandBuilder.buildRequest(
                url = url,
                outputDir = outputDir,
                options = options,
                cookieFile = cookieFile,
                useAria2c = false
            )

            YoutubeDL.getInstance().execute(request, processId) { progress, _, line ->
                onProgress(progress.coerceIn(0f, 100f), line)
            }

            outputDir.listFiles()
                ?.filter { it.isFile && it.length() > 0L && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
                ?.sortedBy { it.lastModified() }
                ?: emptyList()
        }
    }

    fun cancel(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }

    suspend fun updateExtractor(
        channel: YoutubeDL.UpdateChannel = YoutubeDL.UpdateChannel.STABLE
    ): String {
        ensureInitialized()
        return withContext(Dispatchers.IO) {
            try {
                val status = YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, channel)
                val version = YoutubeDL.getInstance().version(context.applicationContext).orEmpty()
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "Atualizado ($version)"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Já está na versão mais recente ($version)"
                    null -> "Status desconhecido ($version)"
                }
            } catch (e: YoutubeDLException) {
                Log.e(TAG, "Failed to update yt-dlp", e)
                throw e
            }
        }
    }

    fun currentVersion(): String? = runCatching {
        YoutubeDL.getInstance().version(context.applicationContext)
    }.getOrNull()

    companion object {
        private const val TAG = "YtDlpEngine"
    }
}
