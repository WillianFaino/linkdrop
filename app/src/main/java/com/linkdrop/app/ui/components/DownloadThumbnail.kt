package com.linkdrop.app.ui.components

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Gif
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.linkdrop.app.data.storage.MediaGalleryHelper
import com.linkdrop.app.domain.GalleryItemMapper
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.SocialPlatform
import com.linkdrop.app.ui.theme.platformBrandColor

@Composable
fun DownloadThumbnail(
    thumbnailUrl: String?,
    savedUris: List<String>,
    primaryMimeType: String,
    modeName: String,
    platform: SocialPlatform,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val firstSavedUri = savedUris.firstOrNull().orEmpty()
    val mediaType = remember(primaryMimeType, modeName, firstSavedUri) {
        GalleryItemMapper.inferMediaType(primaryMimeType, modeName, firstSavedUri)
    }
    val brandColor = remember(platform) { platformBrandColor(platform) }
    var remoteFailed by remember(thumbnailUrl) { mutableStateOf(false) }

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center
    ) {
        when {
            !thumbnailUrl.isNullOrBlank() && !remoteFailed -> {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { remoteFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            }

            firstSavedUri.isNotBlank() && (mediaType == MediaItemType.IMAGE || mediaType == MediaItemType.GIF) -> {
                AsyncImage(
                    model = Uri.parse(firstSavedUri),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            firstSavedUri.isNotBlank() && mediaType == MediaItemType.VIDEO -> {
                val thumbBmp by produceState<Bitmap?>(initialValue = null, firstSavedUri) {
                    value = MediaGalleryHelper.loadVideoThumbnail(context, firstSavedUri)
                }
                if (thumbBmp != null) {
                    Image(
                        bitmap = thumbBmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    FallbackTypeIcon(mediaType = mediaType, tint = brandColor)
                }
            }

            else -> {
                FallbackTypeIcon(mediaType = mediaType, tint = brandColor)
            }
        }
    }
}

@Composable
private fun FallbackTypeIcon(
    mediaType: MediaItemType,
    tint: Color
) {
    val icon = when (mediaType) {
        MediaItemType.VIDEO -> Icons.Default.PlayCircle
        MediaItemType.AUDIO -> Icons.Default.MusicNote
        MediaItemType.GIF -> Icons.Default.Gif
        MediaItemType.IMAGE -> Icons.Default.Image
    }
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier.size(26.dp)
    )
}
