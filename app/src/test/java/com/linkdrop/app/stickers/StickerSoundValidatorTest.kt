package com.linkdrop.app.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerSoundValidatorTest {

    private fun buildSyntheticOggOpus(
        durationMs: Long,
        preSkip: Int = 312,
        totalSizeBytes: Int = 80
    ): ByteArray {
        val bytes = ByteArray(totalSizeBytes.coerceAtLeast(74))
        "OggS".encodeToByteArray().copyInto(bytes, destinationOffset = 0)
        "OpusHead".encodeToByteArray().copyInto(bytes, destinationOffset = 28)
        bytes[38] = (preSkip and 0xFF).toByte()
        bytes[39] = ((preSkip shr 8) and 0xFF).toByte()

        val lastPageOffset = (bytes.size - 27).coerceAtLeast(47)
        "OggS".encodeToByteArray().copyInto(bytes, destinationOffset = lastPageOffset)
        val granulePosition = preSkip.toLong() + durationMs * 48L
        for (b in 0 until 8) {
            bytes[lastPageOffset + 6 + b] = ((granulePosition ushr (b * 8)) and 0xFFL).toByte()
        }
        return bytes
    }

    @Test
    fun `isSupportedSoundFileName validates extension, length, and path safety`() {
        assertTrue(StickerSoundValidator.isSupportedSoundFileName("st_abc123.opus"))
        assertTrue(StickerSoundValidator.isSupportedSoundFileName("sound.m4a"))

        assertFalse(StickerSoundValidator.isSupportedSoundFileName(null))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName(""))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName(".opus"))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName("audio.mp3"))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName("../st_1.opus"))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName("dir/st_1.opus"))
        assertFalse(StickerSoundValidator.isSupportedSoundFileName("a".repeat(125) + ".opus"))
    }

    @Test
    fun `validateOggOpusBytes accepts valid header, duration up to 10s, and rejects violations`() {
        val validBytes = buildSyntheticOggOpus(durationMs = 4_700L)
        assertTrue(StickerSoundValidator.isOggOpus(validBytes))
        assertEquals(4_700L, StickerSoundValidator.validateOggOpusBytes(validBytes))

        val tooLongBytes = buildSyntheticOggOpus(durationMs = 10_500L)
        assertThrows(IllegalStateException::class.java) {
            StickerSoundValidator.validateOggOpusBytes(tooLongBytes)
        }

        val oversizedBytes = buildSyntheticOggOpus(
            durationMs = 3_000L,
            totalSizeBytes = StickerValidation.MAX_SOUND_BYTES.toInt() + 1
        )
        assertThrows(IllegalStateException::class.java) {
            StickerSoundValidator.validateOggOpusBytes(oversizedBytes)
        }

        assertFalse(StickerSoundValidator.isOggOpus("ID3invalid".encodeToByteArray()))
        assertThrows(IllegalStateException::class.java) {
            StickerSoundValidator.validateOggOpusBytes("ID3invalid".encodeToByteArray())
        }
    }

    @Test
    fun `buildAtempoFilterChain and buildStickerSoundFfmpegCommand match WhatsApp Opus spec`() {
        assertEquals(emptyList<String>(), StickerValidation.buildAtempoFilterChain(1f))
        assertEquals(listOf("atempo=2.0000"), StickerValidation.buildAtempoFilterChain(2f))
        assertEquals(
            listOf("atempo=0.5000", "atempo=0.5000"),
            StickerValidation.buildAtempoFilterChain(0.25f)
        )
        assertEquals(
            listOf("atempo=2.0000", "atempo=2.0000"),
            StickerValidation.buildAtempoFilterChain(4f)
        )

        val cmd = StickerValidation.buildStickerSoundFfmpegCommand(
            ffmpegBinPath = "/bin/ffmpeg",
            inputPath = "/tmp/video.mp4",
            outputPath = "/tmp/sound.opus",
            startMs = 1_500L,
            rawSpanMs = 6_000L,
            speed = 2f,
            bitrateKbps = 32
        )
        assertTrue(cmd.contains("-nostdin"))
        assertTrue(cmd.contains("-vn"))
        assertEquals("1", cmd[cmd.indexOf("-ac") + 1])
        assertEquals("libopus", cmd[cmd.indexOf("-c:a") + 1])
        assertEquals("32k", cmd[cmd.indexOf("-b:a") + 1])
        assertEquals("-1", cmd[cmd.indexOf("-map_metadata") + 1])
        val af = cmd[cmd.indexOf("-af") + 1]
        assertEquals("atempo=2.0000,loudnorm,aresample=48000:async=1:first_pts=0", af)
        assertEquals("3.000", cmd[cmd.lastIndexOf("-t") + 1])
    }

    @Test
    fun `StickerPackCategory covers all four audio and animation folders`() {
        assertEquals(
            StickerPackCategory.STATIC_SILENT,
            StickerPackCategory.of(isAnimated = false, hasSound = false)
        )
        assertEquals(
            StickerPackCategory.STATIC_SOUND,
            StickerPackCategory.of(isAnimated = false, hasSound = true)
        )
        assertEquals(
            StickerPackCategory.ANIMATED_SILENT,
            StickerPackCategory.of(isAnimated = true, hasSound = false)
        )
        assertEquals(
            StickerPackCategory.ANIMATED_SOUND,
            StickerPackCategory.of(isAnimated = true, hasSound = true)
        )
    }
}
