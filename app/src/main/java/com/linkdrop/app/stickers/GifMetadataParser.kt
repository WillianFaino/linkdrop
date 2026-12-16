package com.linkdrop.app.stickers

import android.content.Context
import android.net.Uri
import java.io.BufferedInputStream
import java.io.InputStream

data class GifMetadata(
    val frameCount: Int,
    val durationMs: Long
)

object GifMetadataParser {

    fun readMetadata(context: Context, uri: Uri): GifMetadata? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                parse(stream)
            }
        }.getOrNull()
    }

    fun parse(input: InputStream): GifMetadata? {
        val stream = if (input is BufferedInputStream) input else BufferedInputStream(input)
        val header = readExact(stream, 6) ?: return null
        val headerStr = header.decodeToString()
        if (headerStr != "GIF87a" && headerStr != "GIF89a") return null

        val lsd = readExact(stream, 7) ?: return null
        val lsdPacked = lsd[4].toInt() and 0xFF
        if ((lsdPacked and 0x80) != 0) {
            val gctSize = 3 * (1 shl ((lsdPacked and 0x07) + 1))
            if (!skipExact(stream, gctSize)) return null
        }

        var frameCount = 0
        var totalDurationMs = 0L
        var pendingDelayMs: Long? = null

        while (true) {
            val introducer = stream.read()
            if (introducer == -1 || introducer == 0x3B) break

            when (introducer) {
                0x21 -> {
                    val label = stream.read()
                    if (label == -1) break
                    if (label == 0xF9) {
                        val blockSize = stream.read()
                        if (blockSize == -1) break
                        if (blockSize > 0) {
                            val gce = readExact(stream, blockSize) ?: break
                            if (blockSize >= 4) {
                                val delayCs = (gce[1].toInt() and 0xFF) or ((gce[2].toInt() and 0xFF) shl 8)
                                pendingDelayMs = if (delayCs < 2) 100L else delayCs * 10L
                            }
                        }
                        if (!skipSubBlocks(stream)) break
                    } else {
                        if (!skipSubBlocks(stream)) break
                    }
                }

                0x2C -> {
                    val desc = readExact(stream, 9) ?: break
                    val descPacked = desc[8].toInt() and 0xFF
                    if ((descPacked and 0x80) != 0) {
                        val lctSize = 3 * (1 shl ((descPacked and 0x07) + 1))
                        if (!skipExact(stream, lctSize)) break
                    }
                    if (stream.read() == -1) break
                    if (!skipSubBlocks(stream)) break
                    frameCount++
                    totalDurationMs += pendingDelayMs ?: 100L
                    pendingDelayMs = null
                }

                0x00 -> continue
                else -> break
            }
        }

        if (frameCount <= 0) return null
        return GifMetadata(
            frameCount = frameCount,
            durationMs = if (frameCount == 1) 0L else totalDurationMs
        )
    }

    private fun readExact(stream: InputStream, count: Int): ByteArray? {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = stream.read(buf, offset, count - offset)
            if (read == -1) return null
            offset += read
        }
        return buf
    }

    private fun skipExact(stream: InputStream, count: Int): Boolean {
        var remaining = count.toLong()
        while (remaining > 0L) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                if (stream.read() == -1) return false
                remaining--
            }
        }
        return true
    }

    private fun skipSubBlocks(stream: InputStream): Boolean {
        while (true) {
            val size = stream.read()
            if (size == -1) return false
            if (size == 0) return true
            if (!skipExact(stream, size)) return false
        }
    }
}
