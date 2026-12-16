package com.linkdrop.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.SocialPlatform

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val url: String,
    val platform: String = SocialPlatform.GENERIC.name,
    val title: String,
    val mode: String = MediaMode.AUTO.name,
    val optionsJson: String,
    val status: String = DownloadStatus.QUEUED.name,
    val progress: Float = 0f,
    val statusDetail: String = "",
    val savedUrisJson: String = "[]",
    val primaryMimeType: String = "",
    val thumbnailUrl: String? = null,
    val errorMessage: String? = null,
    val workId: String? = null,
    val priority: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)