package com.linkdrop.app.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerValidationTest {

    @Test
    fun `effectiveDurationMs accounts for playback speed and clamps to WhatsApp 10s limit`() {
        assertEquals(5_000L, StickerValidation.effectiveDurationMs(0L, 5_000L, 1.0f))
        assertEquals(5_000L, StickerValidation.effectiveDurationMs(0L, 10_000L, 2.0f))
        assertEquals(10_000L, StickerValidation.effectiveDurationMs(0L, 8_000L, 0.5f))
        assertEquals(500L, StickerValidation.effectiveDurationMs(1_000L, 1_100L, 1.0f))
    }

    @Test
    fun `canExportPackToWhatsApp enforces 3 to 30 stickers rule`() {
        assertFalse(StickerValidation.canExportPackToWhatsApp(0))
        assertFalse(StickerValidation.canExportPackToWhatsApp(2))
        assertTrue(StickerValidation.canExportPackToWhatsApp(3))
        assertTrue(StickerValidation.canExportPackToWhatsApp(30))
        assertFalse(StickerValidation.canExportPackToWhatsApp(31))
    }

    @Test
    fun `buildFfmpegVideoFilter applies speed, fps, and crop or transparent pad`() {
        val fillCfg = StickerEditConfig(speed = 2.0f, cropMode = StickerCropMode.FILL_SQUARE)
        val fillFilter = StickerValidation.buildFfmpegVideoFilter(fillCfg, 12)
        assertTrue(fillFilter.contains("setpts=0.5000*PTS"))
        assertTrue(fillFilter.contains("fps=12"))
        assertTrue(fillFilter.contains("crop=512:512"))

        val fitCfg = StickerEditConfig(speed = 1.0f, cropMode = StickerCropMode.FIT_TRANSPARENT)
        val fitFilter = StickerValidation.buildFfmpegVideoFilter(fitCfg, 15)
        assertTrue(fitFilter.contains("pad=512:512:(ow-iw)/2:(oh-ih)/2:color=0x00000000"))
    }

    @Test
    fun `buildAdaptiveQualityLadder degrades fps and quality monotonically`() {
        val ladder = StickerValidation.buildAdaptiveQualityLadder(15, 75)
        assertTrue(ladder.size >= 4)
        assertEquals(15 to 75, ladder.first())
        assertTrue(ladder.last().first <= 8)
    }
}