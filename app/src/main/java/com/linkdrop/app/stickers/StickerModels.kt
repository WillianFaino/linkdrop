package com.linkdrop.app.stickers

import com.linkdrop.app.domain.model.MediaItemType
import java.util.Locale

enum class StickerSourceType {
    IMAGE,
    GIF,
    VIDEO;

    val supportsAnimation: Boolean
        get() = this == GIF || this == VIDEO

    val defaultTempExtension: String
        get() = when (this) {
            VIDEO -> "mp4"
            GIF -> "gif"
            IMAGE -> "png"
        }

    companion object {
        fun fromMediaItemType(type: MediaItemType): StickerSourceType = when (type) {
            MediaItemType.VIDEO -> VIDEO
            MediaItemType.GIF -> GIF
            MediaItemType.IMAGE,
            MediaItemType.AUDIO -> IMAGE
        }

        fun fromMimeType(mimeType: String?, uriString: String = ""): StickerSourceType {
            val mime = mimeType.orEmpty().trim().lowercase()
            val path = uriString.lowercase().substringBefore('#').substringBefore('?')
            return when {
                mime == "image/gif" || path.endsWith(".gif") -> GIF
                mime.startsWith("video/") -> VIDEO
                else -> IMAGE
            }
        }

        fun fromRouteArg(raw: String?): StickerSourceType {
            val normalized = raw?.trim().orEmpty()
            return entries.firstOrNull { it.name.equals(normalized, ignoreCase = true) } ?: IMAGE
        }

        fun resolve(
            hint: StickerSourceType,
            detectedMimeType: String?,
            uriString: String = ""
        ): StickerSourceType {
            val mime = detectedMimeType.orEmpty().trim().lowercase()
            return when {
                mime == "image/gif" -> GIF
                mime.startsWith("video/") -> VIDEO
                mime.startsWith("image/") -> IMAGE
                else -> {
                    val fromUri = fromMimeType(null, uriString)
                    if (fromUri != IMAGE) fromUri else hint
                }
            }
        }
    }
}

enum class StickerCropMode(val label: String) {
    FILL_SQUARE("Preencher 1:1"),
    FIT_TRANSPARENT("Encaixar")
}

enum class StickerShape(val label: String) {
    SQUARE("Quadrado"),
    ROUNDED("Arredondado"),
    CIRCLE("Círculo")
}

enum class StickerTextPosition(val label: String) {
    NONE("Sem texto"),
    TOP("Topo"),
    BOTTOM("Rodapé")
}

data class StickerEditConfig(
    val isAnimated: Boolean = true,
    val startMs: Long = 0L,
    val endMs: Long = 5_000L,
    val speed: Float = 1f,
    val cropMode: StickerCropMode = StickerCropMode.FILL_SQUARE,
    val shape: StickerShape = StickerShape.SQUARE,
    val captionText: String = "",
    val captionPosition: StickerTextPosition = StickerTextPosition.BOTTOM,
    val captionTextColorArgb: Long = 0xFFFFFFFFL,
    val removeBackground: Boolean = false,
    val targetFps: Int = 15,
    val qualityLevel: Int = 75
)

data class GeneratedStickerPreview(
    val filePath: String,
    val fileSizeBytes: Long,
    val isAnimated: Boolean,
    val usedFps: Int,
    val usedQuality: Int
)

object StickerValidation {
    const val STICKER_SIZE_PX = 512
    const val TRAY_ICON_SIZE_PX = 96
    const val MAX_DURATION_MS = 10_000L
    const val MIN_DURATION_MS = 500L
    const val RECOMMENDED_MIN_MS = 3_000L
    const val RECOMMENDED_MAX_MS = 6_000L
    const val MIN_PACK_STICKERS = 3
    const val MAX_PACK_STICKERS = 30
    const val MAX_ANIMATED_BYTES = 500L * 1024L
    const val MAX_STATIC_BYTES = 100L * 1024L
    const val MAX_TRAY_ICON_BYTES = 50L * 1024L

    fun effectiveDurationMs(startMs: Long, endMs: Long, speed: Float): Long {
        val rawSpan = (endMs - startMs).coerceAtLeast(MIN_DURATION_MS)
        val safeSpeed = speed.coerceIn(0.25f, 4f)
        return (rawSpan.toFloat() / safeSpeed).toLong()
            .coerceIn(MIN_DURATION_MS, MAX_DURATION_MS)
    }

    fun clampedRawSpanMs(config: StickerEditConfig): Long {
        val maxRaw = (MAX_DURATION_MS * config.speed.coerceIn(0.25f, 4f)).toLong()
            .coerceAtLeast(MIN_DURATION_MS)
        val requested = config.endMs - config.startMs
        return if (requested <= 0L) {
            maxRaw
        } else {
            requested.coerceIn(MIN_DURATION_MS, maxRaw)
        }
    }

    private fun formatSeconds(ms: Long): String =
        String.format(Locale.US, "%.3f", ms.coerceAtLeast(0L) / 1000.0)

    fun canExportPackToWhatsApp(stickerCount: Int): Boolean =
        stickerCount in MIN_PACK_STICKERS..MAX_PACK_STICKERS

    fun buildAdaptiveQualityLadder(preferredFps: Int, preferredQuality: Int): List<Pair<Int, Int>> {
        val baseFps = preferredFps.coerceIn(6, 20)
        val baseQ = preferredQuality.coerceIn(25, 90)
        val candidates = listOf(
            baseFps to baseQ,
            baseFps to (baseQ - 15).coerceAtLeast(35),
            minOf(baseFps, 12) to (baseQ - 25).coerceAtLeast(30),
            minOf(baseFps, 10) to 40,
            8 to 32,
            6 to 24
        )
        return candidates.distinct()
    }

    fun chooseNextLadderIndex(
        currentIndex: Int,
        ladder: List<Pair<Int, Int>>,
        outputBytes: Long,
        maxBytes: Long = MAX_ANIMATED_BYTES
    ): Int? {
        if (outputBytes <= maxBytes) return null
        if (currentIndex + 1 >= ladder.size) return null

        val overshoot = outputBytes.toDouble() / maxBytes.coerceAtLeast(1L).toDouble()
        val currentFps = ladder[currentIndex].first
        val lowerFpsIdx = (currentIndex + 1 until ladder.size).firstOrNull { ladder[it].first < currentFps }

        return when {
            overshoot > 1.65 -> {
                val jumpTwo = (currentIndex + 2).coerceAtMost(ladder.lastIndex)
                maxOf(jumpTwo, lowerFpsIdx ?: jumpTwo).coerceAtMost(ladder.lastIndex)
            }
            overshoot > 1.25 -> lowerFpsIdx ?: (currentIndex + 1)
            else -> currentIndex + 1
        }
    }

    fun buildFfmpegVideoFilter(
        config: StickerEditConfig,
        fps: Int,
        sourceType: StickerSourceType = StickerSourceType.VIDEO
    ): String {
        val speedFactor = String.format(Locale.US, "%.4f", 1.0f / config.speed.coerceIn(0.25f, 4f))
        val geometry = when (config.cropMode) {
            StickerCropMode.FILL_SQUARE ->
                "scale=512:512:force_original_aspect_ratio=increase,crop=512:512"
            StickerCropMode.FIT_TRANSPARENT ->
                "scale=512:512:force_original_aspect_ratio=decrease,pad=512:512:(ow-iw)/2:(oh-ih)/2:color=0x00000000"
        }
        if (sourceType != StickerSourceType.GIF) {
            return "setpts=$speedFactor*PTS,fps=$fps,format=rgba,$geometry"
        }
        val spanSec = formatSeconds(clampedRawSpanMs(config))
        val trimPrefix = if (config.startMs > 0L) {
            "trim=start=${formatSeconds(config.startMs)}:duration=$spanSec"
        } else {
            "trim=duration=$spanSec"
        }
        return "$trimPrefix,setpts=$speedFactor*(PTS-STARTPTS),fps=$fps,format=rgba,$geometry"
    }

    fun buildAnimatedFfmpegCommand(
        ffmpegBinPath: String,
        inputPath: String,
        outputPath: String,
        sourceType: StickerSourceType,
        config: StickerEditConfig,
        fps: Int,
        quality: Int,
        maskPath: String? = null,
        captionPath: String? = null
    ): List<String> {
        val cmd = mutableListOf(ffmpegBinPath, "-nostdin", "-y")
        val rawSpanMs = clampedRawSpanMs(config)
        if (sourceType != StickerSourceType.GIF) {
            cmd += listOf(
                "-ss", formatSeconds(config.startMs),
                "-t", formatSeconds(rawSpanMs)
            )
        } else {
            cmd += listOf("-ignore_loop", "1")
        }
        cmd += listOf("-i", inputPath)

        var nextInputIndex = 1
        val maskIdx = if (maskPath != null) {
            cmd += listOf("-i", maskPath)
            nextInputIndex++
        } else -1
        val capIdx = if (captionPath != null) {
            cmd += listOf("-i", captionPath)
            nextInputIndex++
        } else -1

        val baseFilter = buildFfmpegVideoFilter(config, fps, sourceType)
        var currentLabel = "base"
        val filterComplex = buildString {
            append("[0:v]").append(baseFilter).append("[").append(currentLabel).append("]")
            if (maskIdx >= 0) {
                append(";[").append(currentLabel).append("][").append(maskIdx).append(":v]alphamerge[shaped]")
                currentLabel = "shaped"
            }
            if (capIdx >= 0) {
                append(";[").append(currentLabel).append("][").append(capIdx).append(":v]overlay=0:0[final]")
                currentLabel = "final"
            }
        }
        val finalMap = "[$currentLabel]"
        val effectiveDurationSec = formatSeconds(
            effectiveDurationMs(config.startMs, config.startMs + rawSpanMs, config.speed)
        )

        cmd += listOf(
            "-filter_complex", filterComplex,
            "-map", finalMap,
            "-c:v", "libwebp_anim",
            "-pix_fmt", "yuva420p",
            "-lossless", "0",
            "-compression_level", "3",
            "-preset", "default",
            "-q:v", quality.toString(),
            "-loop", "0",
            "-an",
            "-fps_mode", "passthrough",
            "-t", effectiveDurationSec,
            outputPath
        )
        return cmd
    }
}