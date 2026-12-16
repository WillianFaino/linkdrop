package com.linkdrop.app.stickers

import java.util.Locale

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

    fun buildFfmpegVideoFilter(config: StickerEditConfig, fps: Int): String {
        val speedFactor = String.format(Locale.US, "%.4f", 1.0f / config.speed.coerceIn(0.25f, 4f))
        val geometry = when (config.cropMode) {
            StickerCropMode.FILL_SQUARE ->
                "scale=512:512:force_original_aspect_ratio=increase,crop=512:512"
            StickerCropMode.FIT_TRANSPARENT ->
                "scale=512:512:force_original_aspect_ratio=decrease,pad=512:512:(ow-iw)/2:(oh-ih)/2:color=0x00000000"
        }
        return "setpts=$speedFactor*PTS,fps=$fps,format=rgba,$geometry"
    }
}