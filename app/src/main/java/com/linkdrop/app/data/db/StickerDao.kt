package com.linkdrop.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StickerDao {
    @Query("SELECT * FROM sticker_packs ORDER BY updatedAt DESC")
    fun observeAllPacks(): Flow<List<StickerPackEntity>>

    @Query("SELECT * FROM sticker_packs ORDER BY updatedAt DESC")
    suspend fun getAllPacksOnce(): List<StickerPackEntity>

    @Query("SELECT * FROM sticker_packs WHERE id = :packId LIMIT 1")
    suspend fun getPackById(packId: String): StickerPackEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPack(pack: StickerPackEntity)

    @Query("UPDATE sticker_packs SET imageDataVersion = imageDataVersion + 1, updatedAt = :updatedAt WHERE id = :packId")
    suspend fun bumpPackVersion(packId: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM sticker_packs WHERE id = :packId")
    suspend fun deletePack(packId: String)

    @Query("SELECT * FROM sticker_items WHERE packId = :packId ORDER BY sortOrder ASC, createdAt ASC")
    fun observeStickersInPack(packId: String): Flow<List<StickerItemEntity>>

    @Query("SELECT * FROM sticker_items WHERE packId = :packId ORDER BY sortOrder ASC, createdAt ASC")
    suspend fun getStickersInPackOnce(packId: String): List<StickerItemEntity>

    @Query("SELECT * FROM sticker_items")
    fun observeAllStickers(): Flow<List<StickerItemEntity>>

    @Query("SELECT * FROM sticker_items WHERE id = :stickerId LIMIT 1")
    suspend fun getStickerById(stickerId: String): StickerItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSticker(item: StickerItemEntity)

    @Query("DELETE FROM sticker_items WHERE id = :stickerId")
    suspend fun deleteSticker(stickerId: String)
}