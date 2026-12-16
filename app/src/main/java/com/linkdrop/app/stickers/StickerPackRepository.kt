package com.linkdrop.app.stickers

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import com.linkdrop.app.BuildConfig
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
        isAnimated: Boolean
    ): StickerPackEntity = withContext(Dispatchers.IO) {
        val packId = "pack_${UUID.randomUUID().toString().take(8)}"
        val dir = packDir(packId)
        val trayName = "tray.png"
        createPlaceholderTrayIcon(File(dir, trayName))

        val entity = StickerPackEntity(
            id = packId,
            name = name.trim().ifBlank { "Minhas Figurinhas" },
            publisher = publisher.trim().ifBlank { "LinkDrop" },
            isAnimated = isAnimated,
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
        emojis: String = "✨,😂"
    ): StickerItemEntity = withContext(Dispatchers.IO) {
        val pack = dao.getPackById(packId)
            ?: throw IllegalStateException("Pacote não encontrado.")
        if (pack.isAnimated != isAnimated) {
            throw IllegalStateException(
                if (pack.isAnimated) "Este pacote aceita apenas figurinhas animadas."
                else "Este pacote aceita apenas figurinhas estáticas."
            )
        }

        val currentItems = dao.getStickersInPackOnce(packId)
        if (currentItems.size >= StickerValidation.MAX_PACK_STICKERS) {
            throw IllegalStateException("O pacote atingiu o limite máximo de 30 figurinhas do WhatsApp.")
        }

        val stickerId = UUID.randomUUID().toString().take(12)
        val fileName = "st_$stickerId.webp"
        val destFile = stickerFile(packId, fileName)
        generatedWebpFile.copyTo(destFile, overwrite = true)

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
        if (targetPack.isAnimated != item.isAnimated) {
            throw IllegalStateException("O pacote de destino precisa ser do mesmo tipo (Animado/Estático).")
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

    fun buildAddToWhatsAppIntent(pack: StickerPackEntity): Intent {
        val authority = "${BuildConfig.APPLICATION_ID}.stickercontentprovider"
        return Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
            putExtra("sticker_pack_id", pack.id)
            putExtra("sticker_pack_authority", authority)
            putExtra("sticker_pack_name", pack.name)
        }
    }

    private fun generateTrayIconFromWebp(webpFile: File, outputPng: File) {
        val decoded = BitmapFactory.decodeFile(webpFile.absolutePath)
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