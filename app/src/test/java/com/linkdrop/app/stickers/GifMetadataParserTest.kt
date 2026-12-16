package com.linkdrop.app.stickers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class GifMetadataParserTest {

    @Test
    fun `parse sums delays across multi-frame GIF89a with GCE`() {
        val bytes = buildGif(
            header = "GIF89a",
            frameDelaysCs = listOf(10, 8, 12)
        )
        val meta = GifMetadataParser.parse(ByteArrayInputStream(bytes))
        assertNotNull(meta)
        assertEquals(3, meta!!.frameCount)
        assertEquals(300L, meta.durationMs)
    }

    @Test
    fun `parse defaults GCE delays 0 and 1 to 100ms per frame`() {
        val bytes = buildGif(
            header = "GIF89a",
            frameDelaysCs = listOf(0, 1, 5)
        )
        val meta = GifMetadataParser.parse(ByteArrayInputStream(bytes))
        assertNotNull(meta)
        assertEquals(3, meta!!.frameCount)
        assertEquals(250L, meta.durationMs)
    }

    @Test
    fun `parse skips Global Color Table, Netscape extension, Comment extension, and Local Color Table`() {
        val bytes = buildGif(
            header = "GIF89a",
            includeGlobalColorTable = true,
            includeNetscapeExtension = true,
            includeCommentExtension = true,
            includeLocalColorTableOnEveryFrame = true,
            frameDelaysCs = listOf(20, 30)
        )
        val meta = GifMetadataParser.parse(ByteArrayInputStream(bytes))
        assertNotNull(meta)
        assertEquals(2, meta!!.frameCount)
        assertEquals(500L, meta.durationMs)
    }

    @Test
    fun `parse returns duration 0 for single-frame GIF87a and GIF89a`() {
        val gif87a = buildGif(header = "GIF87a", frameDelaysCs = listOf(null))
        val meta87a = GifMetadataParser.parse(ByteArrayInputStream(gif87a))
        assertNotNull(meta87a)
        assertEquals(1, meta87a!!.frameCount)
        assertEquals(0L, meta87a.durationMs)

        val gif89a = buildGif(header = "GIF89a", frameDelaysCs = listOf(15))
        val meta89a = GifMetadataParser.parse(ByteArrayInputStream(gif89a))
        assertNotNull(meta89a)
        assertEquals(1, meta89a!!.frameCount)
        assertEquals(0L, meta89a.durationMs)
    }

    @Test
    fun `parse returns null for non-GIF or empty inputs`() {
        assertNull(GifMetadataParser.parse(ByteArrayInputStream(byteArrayOf())))
        val pngMagic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        assertNull(GifMetadataParser.parse(ByteArrayInputStream(pngMagic)))
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70)
        assertNull(GifMetadataParser.parse(ByteArrayInputStream(mp4Header)))
    }

    private fun buildGif(
        header: String,
        includeGlobalColorTable: Boolean = false,
        includeNetscapeExtension: Boolean = false,
        includeCommentExtension: Boolean = false,
        includeLocalColorTableOnEveryFrame: Boolean = false,
        frameDelaysCs: List<Int?>
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(header.toByteArray(Charsets.US_ASCII))

        // Logical Screen Descriptor: 2x2, optional 4-color GCT (3 * 4 = 12 bytes)
        val lsdPacked = if (includeGlobalColorTable) 0x81 else 0x00
        out.write(byteArrayOf(0x02, 0x00, 0x02, 0x00, lsdPacked.toByte(), 0x00, 0x00))
        if (includeGlobalColorTable) {
            out.write(ByteArray(12) { it.toByte() })
        }

        if (includeNetscapeExtension) {
            out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))
        }

        if (includeCommentExtension) {
            out.write(byteArrayOf(0x21, 0xFE.toByte(), 0x08))
            out.write("LinkDrop".toByteArray(Charsets.US_ASCII))
            out.write(0x00)
        }

        for (delayCs in frameDelaysCs) {
            if (delayCs != null) {
                out.write(
                    byteArrayOf(
                        0x21,
                        0xF9.toByte(),
                        0x04,
                        0x00,
                        (delayCs and 0xFF).toByte(),
                        ((delayCs ushr 8) and 0xFF).toByte(),
                        0x00,
                        0x00
                    )
                )
            }
            val descPacked = if (includeLocalColorTableOnEveryFrame) 0x80 else 0x00
            out.write(byteArrayOf(0x2C, 0x00, 0x00, 0x00, 0x00, 0x02, 0x00, 0x02, 0x00, descPacked.toByte()))
            if (includeLocalColorTableOnEveryFrame) {
                // 2 colors -> 3 * 2 = 6 bytes
                out.write(ByteArray(6) { 0x55 })
            }
            // LZW minimum code size + 1 sub-block + block terminator
            out.write(byteArrayOf(0x02, 0x02, 0x44, 0x01, 0x00))
        }

        out.write(0x3B)
        return out.toByteArray()
    }
}
