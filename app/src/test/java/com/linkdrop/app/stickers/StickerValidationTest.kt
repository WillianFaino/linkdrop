package com.linkdrop.app.stickers

import com.linkdrop.app.domain.model.MediaItemType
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

    @Test
    fun `StickerSourceType maps media types, mimes, route args, and resolves overrides`() {
        assertEquals(StickerSourceType.VIDEO, StickerSourceType.fromMediaItemType(MediaItemType.VIDEO))
        assertEquals(StickerSourceType.GIF, StickerSourceType.fromMediaItemType(MediaItemType.GIF))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.fromMediaItemType(MediaItemType.IMAGE))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.fromMediaItemType(MediaItemType.AUDIO))

        assertEquals(StickerSourceType.GIF, StickerSourceType.fromMimeType("image/gif"))
        assertEquals(StickerSourceType.GIF, StickerSourceType.fromMimeType(null, "file:///storage/test.GIF?v=1#frag"))
        assertEquals(StickerSourceType.VIDEO, StickerSourceType.fromMimeType("video/mp4"))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.fromMimeType("image/jpeg"))

        assertEquals(StickerSourceType.GIF, StickerSourceType.fromRouteArg("gif"))
        assertEquals(StickerSourceType.VIDEO, StickerSourceType.fromRouteArg("VIDEO"))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.fromRouteArg("unknown"))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.fromRouteArg(null))

        assertEquals(StickerSourceType.GIF, StickerSourceType.resolve(StickerSourceType.VIDEO, "image/gif", "content://media/1"))
        assertEquals(StickerSourceType.VIDEO, StickerSourceType.resolve(StickerSourceType.IMAGE, "video/webm", "content://media/1"))
        assertEquals(StickerSourceType.IMAGE, StickerSourceType.resolve(StickerSourceType.VIDEO, "image/png", "content://media/1"))
        assertEquals(StickerSourceType.GIF, StickerSourceType.resolve(StickerSourceType.IMAGE, null, "file:///tmp/anim.gif"))
        assertEquals(StickerSourceType.VIDEO, StickerSourceType.resolve(StickerSourceType.VIDEO, null, "content://media/42"))

        assertTrue(StickerSourceType.GIF.supportsAnimation)
        assertTrue(StickerSourceType.VIDEO.supportsAnimation)
        assertFalse(StickerSourceType.IMAGE.supportsAnimation)

        assertEquals("mp4", StickerSourceType.VIDEO.defaultTempExtension)
        assertEquals("gif", StickerSourceType.GIF.defaultTempExtension)
        assertEquals("png", StickerSourceType.IMAGE.defaultTempExtension)
    }

    @Test
    fun `clampedRawSpanMs handles normal, minimum, speed cap, and unknown duration fallback`() {
        assertEquals(4_000L, StickerValidation.clampedRawSpanMs(StickerEditConfig(startMs = 1_000L, endMs = 5_000L, speed = 1f)))
        assertEquals(500L, StickerValidation.clampedRawSpanMs(StickerEditConfig(startMs = 1_000L, endMs = 1_100L, speed = 1f)))
        assertEquals(5_000L, StickerValidation.clampedRawSpanMs(StickerEditConfig(startMs = 0L, endMs = 9_000L, speed = 0.5f)))
        assertEquals(20_000L, StickerValidation.clampedRawSpanMs(StickerEditConfig(startMs = 0L, endMs = 25_000L, speed = 2.0f)))
        assertEquals(10_000L, StickerValidation.clampedRawSpanMs(StickerEditConfig(startMs = 0L, endMs = 0L, speed = 1f)))
    }

    @Test
    fun `buildFfmpegVideoFilter uses post-decode trim for GIF sources`() {
        val zeroStart = StickerValidation.buildFfmpegVideoFilter(
            config = StickerEditConfig(startMs = 0L, endMs = 5_000L, speed = 1f),
            fps = 12,
            sourceType = StickerSourceType.GIF
        )
        assertTrue(zeroStart.startsWith("trim=duration=5.000,setpts=1.0000*(PTS-STARTPTS),fps=12"))

        val nonZeroStart = StickerValidation.buildFfmpegVideoFilter(
            config = StickerEditConfig(startMs = 1_500L, endMs = 5_500L, speed = 2f),
            fps = 15,
            sourceType = StickerSourceType.GIF
        )
        assertTrue(nonZeroStart.startsWith("trim=start=1.500:duration=4.000,setpts=0.5000*(PTS-STARTPTS),fps=15"))
    }

    @Test
    fun `buildAnimatedFfmpegCommand omits input seek for GIF and applies optimized WebP flags`() {
        val videoCmd = StickerValidation.buildAnimatedFfmpegCommand(
            ffmpegBinPath = "/bin/ffmpeg",
            inputPath = "/tmp/in.mp4",
            outputPath = "/tmp/out.webp",
            sourceType = StickerSourceType.VIDEO,
            config = StickerEditConfig(startMs = 1_000L, endMs = 4_000L),
            fps = 15,
            quality = 75
        )
        val ssIdx = videoCmd.indexOf("-ss")
        val inputIdx = videoCmd.indexOf("-i")
        assertTrue(ssIdx in 0 until inputIdx)
        assertTrue(videoCmd.indexOf("-t") in 0 until inputIdx)
        assertTrue(videoCmd.contains("-nostdin"))
        assertFalse(videoCmd.contains("-ignore_loop"))
        assertEquals("libwebp_anim", videoCmd[videoCmd.indexOf("-c:v") + 1])
        assertEquals("yuva420p", videoCmd[videoCmd.indexOf("-pix_fmt") + 1])
        assertEquals("3", videoCmd[videoCmd.indexOf("-compression_level") + 1])
        assertEquals("passthrough", videoCmd[videoCmd.indexOf("-fps_mode") + 1])
        val videoMapIdx = videoCmd.indexOf("-map")
        assertEquals("[base]", videoCmd[videoMapIdx + 1])
        val videoOutTIdx = videoCmd.lastIndexOf("-t")
        assertTrue(videoOutTIdx > videoMapIdx)
        assertEquals("3.000", videoCmd[videoOutTIdx + 1])

        val gifCmd = StickerValidation.buildAnimatedFfmpegCommand(
            ffmpegBinPath = "/bin/ffmpeg",
            inputPath = "/tmp/in.gif",
            outputPath = "/tmp/out.webp",
            sourceType = StickerSourceType.GIF,
            config = StickerEditConfig(startMs = 1_000L, endMs = 4_000L),
            fps = 12,
            quality = 60,
            maskPath = "/tmp/mask.png",
            captionPath = "/tmp/caption.png"
        )
        val gifInputIdx = gifCmd.indexOf("-i")
        assertFalse(gifCmd.contains("-ss"))
        assertTrue(gifCmd.contains("-nostdin"))
        val ignoreLoopIdx = gifCmd.indexOf("-ignore_loop")
        assertTrue(ignoreLoopIdx in 0 until gifInputIdx)
        assertEquals("1", gifCmd[ignoreLoopIdx + 1])
        assertFalse(gifCmd.subList(0, gifInputIdx).contains("-t"))
        assertEquals("libwebp_anim", gifCmd[gifCmd.indexOf("-c:v") + 1])
        assertEquals("yuva420p", gifCmd[gifCmd.indexOf("-pix_fmt") + 1])
        assertEquals("3", gifCmd[gifCmd.indexOf("-compression_level") + 1])
        assertEquals("passthrough", gifCmd[gifCmd.indexOf("-fps_mode") + 1])
        val filterGraph = gifCmd[gifCmd.indexOf("-filter_complex") + 1]
        assertTrue(filterGraph.contains("trim=start=1.000:duration=3.000"))
        assertTrue(filterGraph.contains("[base][1:v]alphamerge[shaped]"))
        assertTrue(filterGraph.contains("[shaped][2:v]overlay=0:0[final]"))
        val gifMapIdx = gifCmd.indexOf("-map")
        assertEquals("[final]", gifCmd[gifMapIdx + 1])
        val gifOutTIdx = gifCmd.lastIndexOf("-t")
        assertTrue(gifOutTIdx > gifMapIdx)
        assertEquals("3.000", gifCmd[gifOutTIdx + 1])
    }

    @Test
    fun `chooseNextLadderIndex steps sequentially on small overshoot and skips on heavy overshoot`() {
        val ladder = StickerValidation.buildAdaptiveQualityLadder(15, 75)
        assertTrue(ladder.size >= 4)

        val slightOvershootNext = StickerValidation.chooseNextLadderIndex(
            currentIndex = 0,
            ladder = ladder,
            outputBytes = StickerValidation.MAX_ANIMATED_BYTES + 20_000L
        )
        assertEquals(1, slightOvershootNext)

        val heavyOvershootNext = StickerValidation.chooseNextLadderIndex(
            currentIndex = 0,
            ladder = ladder,
            outputBytes = StickerValidation.MAX_ANIMATED_BYTES * 3L
        )
        assertTrue(heavyOvershootNext != null && heavyOvershootNext > 1)

        val endOfLadder = StickerValidation.chooseNextLadderIndex(
            currentIndex = ladder.lastIndex,
            ladder = ladder,
            outputBytes = StickerValidation.MAX_ANIMATED_BYTES * 2L
        )
        assertTrue(endOfLadder == null)
    }
}