package com.linkdrop.app.stickers

import java.io.File

object StickerSoundValidator {
    private const val OPUS_EXTENSION = ".opus"
    private const val M4A_EXTENSION = ".m4a"
    private const val OPUS_SAMPLE_RATE = 48_000L

    fun isSupportedSoundFileName(fileName: String?): Boolean {
        if (fileName.isNullOrBlank()) return false
        if (fileName.length > StickerValidation.SOUND_FILE_NAME_MAX_CHARS) return false
        if (fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) return false
        val ext = when {
            fileName.endsWith(OPUS_EXTENSION) -> OPUS_EXTENSION
            fileName.endsWith(M4A_EXTENSION) -> M4A_EXTENSION
            else -> return false
        }
        return fileName.length > ext.length
    }

    fun isOggOpus(bytes: ByteArray): Boolean {
        return bytes.size >= 47 &&
            startsWithAscii(bytes, 0, "OggS") &&
            startsWithAscii(bytes, 28, "OpusHead")
    }

    fun oggOpusDurationMs(bytes: ByteArray): Long {
        if (!isOggOpus(bytes)) return -1L
        val preSkip = (bytes[38].toInt() and 0xFF) or ((bytes[39].toInt() and 0xFF) shl 8)
        for (i in (bytes.size - 27) downTo 0) {
            if (startsWithAscii(bytes, i, "OggS")) {
                var granulePosition = 0L
                for (b in 7 downTo 0) {
                    granulePosition = (granulePosition shl 8) or (bytes[i + 6 + b].toLong() and 0xFFL)
                }
                if (granulePosition <= preSkip) {
                    return -1L
                }
                return (granulePosition - preSkip) * 1000L / OPUS_SAMPLE_RATE
            }
        }
        return -1L
    }

    fun validateOggOpusBytes(bytes: ByteArray): Long {
        if (bytes.isEmpty()) {
            throw IllegalStateException("O arquivo de áudio da figurinha está vazio.")
        }
        if (bytes.size.toLong() > StickerValidation.MAX_SOUND_BYTES) {
            val sizeKb = (bytes.size.toLong() + 1023L) / 1024L
            val maxKb = StickerValidation.MAX_SOUND_BYTES / 1024L
            throw IllegalStateException("O áudio da figurinha tem ${sizeKb} KB e excede o limite de ${maxKb} KB do WhatsApp.")
        }
        if (!isOggOpus(bytes)) {
            throw IllegalStateException("O áudio da figurinha não está no formato Ogg Opus válido.")
        }
        val durationMs = oggOpusDurationMs(bytes)
        if (durationMs <= 0L) {
            throw IllegalStateException("Não foi possível ler a duração do áudio Ogg Opus.")
        }
        if (durationMs > StickerValidation.MAX_SOUND_DURATION_MS) {
            throw IllegalStateException("O áudio da figurinha excede a duração máxima de 10 segundos do WhatsApp.")
        }
        return durationMs
    }

    fun validateOggOpusFile(file: File): Long {
        if (!file.exists()) {
            throw IllegalStateException("Arquivo de áudio da figurinha não encontrado.")
        }
        val size = file.length()
        if (size <= 0L) {
            throw IllegalStateException("O arquivo de áudio da figurinha está vazio.")
        }
        if (size > StickerValidation.MAX_SOUND_BYTES) {
            val sizeKb = (size + 1023L) / 1024L
            val maxKb = StickerValidation.MAX_SOUND_BYTES / 1024L
            throw IllegalStateException("O áudio da figurinha tem ${sizeKb} KB e excede o limite de ${maxKb} KB do WhatsApp.")
        }
        return validateOggOpusBytes(file.readBytes())
    }

    private fun startsWithAscii(bytes: ByteArray, offset: Int, ascii: String): Boolean {
        if (bytes.size < offset + ascii.length) return false
        for (i in ascii.indices) {
            if (bytes[offset + i] != ascii[i].code.toByte()) return false
        }
        return true
    }
}
