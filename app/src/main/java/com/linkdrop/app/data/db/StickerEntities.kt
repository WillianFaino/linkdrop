package com.linkdrop.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sticker_packs")
data class StickerPackEntity(
    @PrimaryKey val id: String,
    val name: String,
    val publisher: String,
    val isAnimated: Boolean,
    val hasSound: Boolean = false,
    val trayIconFile: String,
    val imageDataVersion: Int = 1,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sticker_items",
    foreignKeys = [
        ForeignKey(
            entity = StickerPackEntity::class,
            parentColumns = ["id"],
            childColumns = ["packId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("packId")]
)
data class StickerItemEntity(
    @PrimaryKey val id: String,
    val packId: String,
    val fileName: String,
    val emojis: String = "✨,😂",
    val fileSizeBytes: Long,
    val isAnimated: Boolean,
    val soundFileName: String? = null,
    val soundFileSizeBytes: Long = 0L,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
) {
    val hasSound: Boolean
        get() = !soundFileName.isNullOrBlank()
}