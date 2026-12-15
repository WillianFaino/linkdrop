package com.linkdrop.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress, statusDetail = :detail, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(id: String, status: String, progress: Float, detail: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = :status, progress = 100, statusDetail = :detail, savedUrisJson = :savedUrisJson, primaryMimeType = :mimeType, errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markCompleted(id: String, status: String, detail: String, savedUrisJson: String, mimeType: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = :status, errorMessage = :errorMessage, statusDetail = :detail, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markFailed(id: String, status: String, errorMessage: String, detail: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}