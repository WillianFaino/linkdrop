package com.linkdrop.app.engine

import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.MediaMode
import java.io.File

data class EngineResultFile(
    val file: File,
    val type: MediaItemType
)

class HybridDownloadEngine(
    private val ytDlpEngine: YtDlpEngine,
    private val nativeImageExtractor: NativeImageExtractor
) {

    suspend fun execute(
        url: String,
        stagingDir: File,
        options: DownloadOptions,
        cookieFile: File?,
        processId: String,
        onProgress: (Float, String) -> Unit
    ): List<EngineResultFile> {
        if (options.mode == MediaMode.IMAGE_CAROUSEL) {
            return nativeImageExtractor.extractAndDownload(url, stagingDir, onProgress)
                .map { EngineResultFile(it.file, it.type) }
        }

        if (options.mode == MediaMode.AUTO && UrlParser.isLikelyImageOnlyUrl(url)) {
            return nativeImageExtractor.extractAndDownload(url, stagingDir, onProgress)
                .map { EngineResultFile(it.file, it.type) }
        }

        return try {
            val files = ytDlpEngine.download(
                url = url,
                outputDir = stagingDir,
                options = options,
                cookieFile = cookieFile,
                processId = processId,
                onProgress = onProgress
            )
            if (files.isEmpty()) {
                throw IllegalStateException("Nenhum arquivo gerado pelo yt-dlp.")
            }
            files.map { file ->
                EngineResultFile(file = file, type = inferType(file, options.mode))
            }
        } catch (ytError: Exception) {
            if (options.mode == MediaMode.AUTO) {
                onProgress(15f, "Tentando extração nativa de imagens/carrossel...")
                try {
                    val fallbackFiles = nativeImageExtractor.extractAndDownload(url, stagingDir, onProgress)
                    return fallbackFiles.map { EngineResultFile(it.file, it.type) }
                } catch (_: Exception) {
                    throw ytError
                }
            } else {
                throw ytError
            }
        }
    }

    fun cancel(processId: String) {
        ytDlpEngine.cancel(processId)
    }

    private fun inferType(file: File, mode: MediaMode): MediaItemType {
        val ext = file.extension.lowercase()
        return when {
            mode == MediaMode.GIF || ext == "gif" -> MediaItemType.GIF
            mode == MediaMode.AUDIO || ext in setOf("mp3", "m4a", "opus", "ogg", "wav", "flac") -> MediaItemType.AUDIO
            ext in setOf("jpg", "jpeg", "png", "webp") -> MediaItemType.IMAGE
            else -> MediaItemType.VIDEO
        }
    }
}