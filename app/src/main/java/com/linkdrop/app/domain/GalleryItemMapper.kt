package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.SocialPlatform

enum class GalleryTypeFilter(val label: String, val itemType: MediaItemType?) {
    ALL("Todos", null),
    VIDEO("Vídeos", MediaItemType.VIDEO),
    GIF("GIFs", MediaItemType.GIF),
    IMAGE("Imagens", MediaItemType.IMAGE),
    AUDIO("Áudios", MediaItemType.AUDIO)
}

data class GalleryMediaItem(
    val downloadId: String,
    val uriString: String,
    val title: String,
    val platform: SocialPlatform,
    val mimeType: String,
    val mediaType: MediaItemType,
    val createdAt: Long
)

object GalleryItemMapper {
    fun inferMediaType(mimeType: String, modeName: String, uriString: String = ""): MediaItemType {
        val mime = mimeType.lowercase()
        val uri = uriString.lowercase()
        return when {
            mime == "image/gif" || uri.endsWith(".gif") || modeName == "GIF" -> MediaItemType.GIF
            mime.startsWith("video/") -> MediaItemType.VIDEO
            mime.startsWith("audio/") || modeName == "AUDIO" -> MediaItemType.AUDIO
            mime.startsWith("image/") -> MediaItemType.IMAGE
            else -> MediaItemType.VIDEO
        }
    }

    fun filter(items: List<GalleryMediaItem>, typeFilter: GalleryTypeFilter): List<GalleryMediaItem> {
        val target = typeFilter.itemType ?: return items
        return items.filter { it.mediaType == target }
    }
}