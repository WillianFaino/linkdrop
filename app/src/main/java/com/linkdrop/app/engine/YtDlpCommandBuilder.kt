package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.VideoQuality
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

data class YtDlpOption(val key: String, val value: String? = null)

object YtDlpCommandBuilder {

    fun buildOptions(
        outputTemplate: String,
        options: DownloadOptions,
        cookieFilePath: String? = null,
        useAria2c: Boolean = false
    ): List<YtDlpOption> {
        val args = mutableListOf<YtDlpOption>()

        args += YtDlpOption("-o", outputTemplate)
        args += YtDlpOption("--no-mtime")
        args += YtDlpOption("--no-warnings")

        if (!options.allowPlaylist) {
            args += YtDlpOption("--no-playlist")
        }

        if (!cookieFilePath.isNullOrBlank()) {
            args += YtDlpOption("--cookies", cookieFilePath)
        }

        when (options.mode) {
            MediaMode.AUDIO -> {
                args += YtDlpOption("-x")
                args += YtDlpOption("--audio-format", options.audioFormat.extension)
                args += YtDlpOption("--audio-quality", "0")
                args += YtDlpOption("--embed-thumbnail")
                args += YtDlpOption("--add-metadata")
            }

            MediaMode.GIF -> {
                val preset = options.gifPreset
                args += YtDlpOption(
                    "-f",
                    "bestvideo[height<=720][ext=mp4]/best[height<=720]/best"
                )
                args += YtDlpOption("--recode-video", "gif")
                val filterGraph =
                    "fps=${preset.fps},scale=${preset.width}:-1:flags=lanczos," +
                        "split[s0][s1];" +
                        "[s0]palettegen=max_colors=${preset.maxColors}:stats_mode=diff[p];" +
                        "[s1][p]paletteuse=dither=bayer:bayer_scale=5"
                args += YtDlpOption(
                    "--postprocessor-args",
                    "VideoConvertor+ffmpeg_o:-vf $filterGraph -loop 0"
                )
            }

            MediaMode.AUTO,
            MediaMode.VIDEO,
            MediaMode.IMAGE_CAROUSEL -> {
                args += YtDlpOption("-f", buildVideoFormatSelector(options.videoQuality))
                args += YtDlpOption("--merge-output-format", "mp4")
                if (useAria2c) {
                    args += YtDlpOption("--downloader", "libaria2c.so")
                    args += YtDlpOption("--external-downloader-args", "aria2c:-x 4 -k 1M")
                }
            }
        }

        return args
    }

    fun buildVideoFormatSelector(quality: VideoQuality): String {
        val height = quality.maxHeight
        return if (height == null) {
            "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/bestvideo+bestaudio/best"
        } else {
            "bestvideo[height<=$height][ext=mp4]+bestaudio[ext=m4a]/" +
                "best[height<=$height][ext=mp4]/" +
                "bestvideo[height<=$height]+bestaudio/" +
                "best[height<=$height]/best"
        }
    }

    fun buildRequest(
        url: String,
        outputDir: File,
        options: DownloadOptions,
        cookieFile: File?,
        useAria2c: Boolean = false
    ): YoutubeDLRequest {
        val template = File(outputDir, "%(title).80B [%(id)s].%(ext)s").absolutePath
        val validCookiePath = cookieFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath
        val request = YoutubeDLRequest(url)
        buildOptions(
            outputTemplate = template,
            options = options,
            cookieFilePath = validCookiePath,
            useAria2c = useAria2c
        ).forEach { opt ->
            if (opt.value == null) {
                request.addOption(opt.key)
            } else {
                request.addOption(opt.key, opt.value)
            }
        }
        return request
    }
}
