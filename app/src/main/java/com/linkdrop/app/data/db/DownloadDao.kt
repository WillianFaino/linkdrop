package com.linkdrop.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Query("SELECT * FROM downloads ORDER BY priority DESC, createdAt DESC")
    fun observeAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads ORDER BY priority DESC, createdAt ASC")
    suspend fun getAllOnce(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT COALESCE(MAX(priority), 0) FROM downloads")
    suspend fun getMaxPriority(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DownloadEntity)

    @Query("UPDATE downloads SET status = :status, progress = :progress, statusDetail = :detail, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateProgress(id: String, status: String, progress: Float, detail: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = :status, progress = 100, statusDetail = :detail, savedUrisJson = :savedUrisJson, primaryMimeType = :mimeType, errorMessage = NULL, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markCompleted(id: String, status: String, detail: String, savedUrisJson: String, mimeType: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = :status, errorMessage = :errorMessage, statusDetail = :detail, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markFailed(id: String, status: String, errorMessage: String, detail: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET priority = :priority, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePriority(id: String, priority: Int, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET title = CASE WHEN :title != '' THEN :title ELSE title END, thumbnailUrl = COALESCE(:thumbnailUrl, thumbnailUrl), updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateMetadata(
        id: String,
        title: String,
        thumbnailUrl: String?,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("UPDATE downloads SET status = 'WAITING', statusDetail = 'Aguardando na fila...', errorMessage = NULL, updatedAt = :updatedAt WHERE status = 'PAUSED'")
    suspend fun markPausedAsWaiting(updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'PAUSED', statusDetail = 'Fila pausada', updatedAt = :updatedAt WHERE status IN ('QUEUED', 'EXTRACTING', 'DOWNLOADING', 'CONVERTING')")
    suspend fun markActiveAsPaused(updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE downloads SET status = 'WAITING', progress = 0, statusDetail = 'Na fila para tentar novamente...', errorMessage = NULL, updatedAt = :updatedAt WHERE status IN ('FAILED', 'CANCELLED')")
    suspend fun retryAllFailedAsWaiting(updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM downloads WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinished()
}