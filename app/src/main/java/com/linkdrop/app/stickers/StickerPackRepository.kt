package com.linkdrop.app.stickers

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.os.Build
import com.linkdrop.app.data.db.StickerDao
import com.linkdrop.app.data.db.StickerItemEntity
import com.linkdrop.app.data.db.StickerPackEntity
import com.linkdrop.app.data.storage.MediaStoreSaver
import com.linkdrop.app.domain.model.MediaItemType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class StickerPackRepository(
    private val context: Context,
    private val dao: StickerDao,
    private val mediaStoreSaver: MediaStoreSaver
) {
    private val rootDir: File
        get() = File(context.filesDir, "stickers").apply { if (!exists()) mkdirs() }

    fun observeAllPacks(): Flow<List<StickerPackEntity>> = dao.observeAllPacks()

    fun observeAllStickers(): Flow<List<StickerItemEntity>> = dao.observeAllStickers()

    fun observeStickersInPack(packId: String): Flow<List<StickerItemEntity>> =
        dao.observeStickersInPack(packId)

    suspend fun getPackById(packId: String): StickerPackEntity? = dao.getPackById(packId)

    fun packDir(packId: String): File = File(rootDir, packId).apply { if (!exists()) mkdirs() }

    fun stickerFile(packId: String, fileName: String): File = File(packDir(packId), fileName)

    fun trayIconFile(packId: String, fileName: String): File = File(packDir(packId), fileName)

    suspend fun createPack(
        name: String,
        publisher: String,
        isAnimated: Boolean,
        hasSound: Boolean = false
    ): StickerPackEntity = withContext(Dispatchers.IO) {
        val packId = "pack_${UUID.randomUUID().toString().take(8)}"
        val dir = packDir(packId)
        val trayName = "tray.png"
        createPlaceholderTrayIcon(File(dir, trayName))

        val entity = StickerPackEntity(
            id = packId,
            name = name.trim().ifBlank { "Minhas Figurinhas" }.take(128),
            publisher = publisher.trim().ifBlank { "LinkDrop" }.take(128),
            isAnimated = isAnimated,
            hasSound = hasSound,
            trayIconFile = trayName
        )
        dao.upsertPack(entity)
        entity
    }

    suspend fun deletePack(packId: String) = withContext(Dispatchers.IO) {
        dao.deletePack(packId)
        File(rootDir, packId).deleteRecursively()
    }

    suspend fun addStickerToPack(
        packId: String,
        generatedWebpFile: File,
        isAnimated: Boolean,
        generatedSoundFile: File? = null,
        emojis: String = "✨,😂"
    ): StickerItemEntity = withContext(Dispatchers.IO) {
        val pack = dao.getPackById(packId)
            ?: throw IllegalStateException("Pacote não encontrado.")
        val hasSound = generatedSoundFile != null
        if (pack.isAnimated != isAnimated || pack.hasSound != hasSound) {
            val expectedCategory = StickerPackCategory.of(pack.isAnimated, pack.hasSound).label
            throw IllegalStateException(
                "Este pacote aceita apenas figurinhas da categoria \"$expectedCategory\"."
            )
        }

        val currentItems = dao.getStickersInPackOnce(packId)
        if (currentItems.size >= StickerValidation.MAX_PACK_STICKERS) {
            throw IllegalStateException("O pacote atingiu o limite máximo de 30 figurinhas do WhatsApp.")
        }

        if (generatedSoundFile != null) {
            StickerSoundValidator.validateOggOpusFile(generatedSoundFile)
        }

        val stickerId = UUID.randomUUID().toString().take(12)
        val fileName = "st_$stickerId.webp"
        val destFile = stickerFile(packId, fileName)
        generatedWebpFile.copyTo(destFile, overwrite = true)

        var soundFileName: String? = null
        var soundFileSize = 0L
        if (generatedSoundFile != null) {
            soundFileName = "st_$stickerId.opus"
            val destSound = stickerFile(packId, soundFileName)
            generatedSoundFile.copyTo(destSound, overwrite = true)
            soundFileSize = destSound.length()
        }

        if (currentItems.isEmpty()) {
            generateTrayIconFromWebp(destFile, trayIconFile(packId, pack.trayIconFile))
        }

        val item = StickerItemEntity(
            id = stickerId,
            packId = packId,
            fileName = fileName,
            emojis = emojis,
            fileSizeBytes = destFile.length(),
            isAnimated = isAnimated,
            soundFileName = soundFileName,
            soundFileSizeBytes = soundFileSize,
            sortOrder = (currentItems.maxOfOrNull { it.sortOrder } ?: 0) + 1
        )
        dao.upsertSticker(item)
        dao.bumpPackVersion(packId)
        item
    }

    suspend fun moveSticker(stickerId: String, targetPackId: String) = withContext(Dispatchers.IO) {
        val item = dao.getStickerById(stickerId) ?: return@withContext
        if (item.packId == targetPackId) return@withContext
        val targetPack = dao.getPackById(targetPackId)
            ?: throw IllegalStateException("Pacote de destino não encontrado.")
        if (targetPack.isAnimated != item.isAnimated || targetPack.hasSound != item.hasSound) {
            val categoryLabel = StickerPackCategory.of(item.isAnimated, item.hasSound).label
            throw IllegalStateException("O pacote de destino precisa ser da mesma categoria (\"$categoryLabel\").")
        }
        val targetCount = dao.getStickersInPackOnce(targetPackId).size
        if (targetCount >= StickerValidation.MAX_PACK_STICKERS) {
            throw IllegalStateException("O pacote de destino já tem 30 figurinhas.")
        }

        val src = stickerFile(item.packId, item.fileName)
        val dst = stickerFile(targetPackId, item.fileName)
        if (src.exists()) {
            src.copyTo(dst, overwrite = true)
            src.delete()
        }
        val soundName = item.soundFileName
        if (!soundName.isNullOrBlank()) {
            val srcSound = stickerFile(item.packId, soundName)
            val dstSound = stickerFile(targetPackId, soundName)
            if (srcSound.exists()) {
                srcSound.copyTo(dstSound, overwrite = true)
                srcSound.delete()
            }
        }
        if (targetCount == 0 && dst.exists()) {
            generateTrayIconFromWebp(dst, trayIconFile(targetPackId, targetPack.trayIconFile))
        }

        dao.upsertSticker(item.copy(packId = targetPackId, sortOrder = targetCount + 1))
        dao.bumpPackVersion(item.packId)
        dao.bumpPackVersion(targetPackId)
    }

    suspend fun deleteSticker(stickerId: String) = withContext(Dispatchers.IO) {
        val item = dao.getStickerById(stickerId) ?: return@withContext
        stickerFile(item.packId, item.fileName).delete()
        val soundName = item.soundFileName
        if (!soundName.isNullOrBlank()) {
            stickerFile(item.packId, soundName).delete()
        }
        dao.deleteSticker(stickerId)
        dao.bumpPackVersion(item.packId)
    }

    suspend fun exportStickerToGallery(item: StickerItemEntity, rootFolderName: String) =
        withContext(Dispatchers.IO) {
            val file = stickerFile(item.packId, item.fileName)
            mediaStoreSaver.saveToGallery(
                sourceFile = file,
                type = MediaItemType.IMAGE,
                rootFolderName = rootFolderName
            )
        }

    suspend fun preparePackForWhatsAppExport(packId: String): StickerPackEntity =
        withContext(Dispatchers.IO) {
            val pack = dao.getPackById(packId)
                ?: throw IllegalStateException("Pacote não encontrado.")
            val items = dao.getStickersInPackOnce(packId)
            if (!StickerValidation.canExportPackToWhatsApp(items.size)) {
                throw IllegalStateException(
                    "O pacote precisa ter entre ${StickerValidation.MIN_PACK_STICKERS} e ${StickerValidation.MAX_PACK_STICKERS} figurinhas para o WhatsApp."
                )
            }
            val maxBytes = if (pack.isAnimated) {
                StickerValidation.MAX_ANIMATED_BYTES
            } else {
                StickerValidation.MAX_STATIC_BYTES
            }
            items.forEachIndexed { index, item ->
                val file = stickerFile(packId, item.fileName)
                if (!file.exists() || file.length() == 0L) {
                    throw IllegalStateException("A figurinha ${index + 1} do pacote está ausente ou corrompida.")
                }
                if (file.length() > maxBytes) {
                    val sizeKb = (file.length() + 1023L) / 1024L
                    val limitKb = maxBytes / 1024L
                    throw IllegalStateException(
                        "A figurinha ${index + 1} tem ${sizeKb} KB e excede o limite de ${limitKb} KB do WhatsApp."
                    )
                }
                val soundName = item.soundFileName
                if (!soundName.isNullOrBlank()) {
                    if (!StickerSoundValidator.isSupportedSoundFileName(soundName)) {
                        throw IllegalStateException("Som da figurinha ${index + 1} inválido: nome de arquivo não suportado.")
                    }
                    val soundFile = stickerFile(packId, soundName)
                    runCatching {
                        StickerSoundValidator.validateOggOpusFile(soundFile)
                    }.onFailure { err ->
                        throw IllegalStateException("Som da figurinha ${index + 1} inválido: ${err.message}")
                    }
                }
            }
            val fallbackSticker = items.firstOrNull()?.let { stickerFile(pack.id, it.fileName) }
            ensureTrayIconReady(trayIconFile(pack.id, pack.trayIconFile), fallbackSticker)
            pack
        }

    fun buildAddToWhatsAppIntent(pack: StickerPackEntity, targetPackage: String? = null): Intent =
        WhatsAppStickerIntegration.buildAddPackIntent(
            packId = pack.id,
            packName = pack.name,
            targetPackage = targetPackage
        )

    private fun ensureTrayIconReady(trayFile: File, fallbackStickerFile: File?) {
        if (trayFile.exists() && trayFile.length() in 1L..StickerValidation.MAX_TRAY_ICON_BYTES) {
            return
        }
        if (fallbackStickerFile != null && fallbackStickerFile.exists()) {
            generateTrayIconFromWebp(fallbackStickerFile, trayFile)
        } else {
            createPlaceholderTrayIcon(trayFile)
        }
    }

    private fun generateTrayIconFromWebp(webpFile: File, outputPng: File) {
        val decoded = BitmapFactory.decodeFile(webpFile.absolutePath)
            ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                runCatching {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(webpFile)) { decoder, _, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                }.getOrNull()
            } else {
                null
            }
        if (decoded == null) {
            createPlaceholderTrayIcon(outputPng)
            return
        }
        try {
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                StickerValidation.TRAY_ICON_SIZE_PX,
                StickerValidation.TRAY_ICON_SIZE_PX,
                true
            )
            outputPng.outputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (scaled !== decoded) scaled.recycle()
        } finally {
            decoded.recycle()
        }
        if (!outputPng.exists() || outputPng.length() == 0L || outputPng.length() > StickerValidation.MAX_TRAY_ICON_BYTES) {
            createPlaceholderTrayIcon(outputPng)
        }
    }

    private fun createPlaceholderTrayIcon(outputPng: File) {
        val size = StickerValidation.TRAY_ICON_SIZE_PX
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#10B981"))
        outputPng.outputStream().use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bmp.recycle()
    }
}