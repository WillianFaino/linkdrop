package com.linkdrop.app.ui.screens

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.storage.MediaGalleryHelper
import com.linkdrop.app.domain.GalleryItemMapper
import com.linkdrop.app.domain.GalleryMediaItem
import com.linkdrop.app.domain.GalleryTypeFilter
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.SocialPlatform
import com.linkdrop.app.stickers.StickerSourceType
import com.linkdrop.app.ui.components.EmbeddedAudioPlayer
import com.linkdrop.app.ui.components.EmbeddedVideoPlayer
import com.linkdrop.app.ui.theme.platformBrandColor
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@Composable
fun GalleryScreen(
    app: LinkDropApplication,
    onCreateSticker: (uriString: String, sourceType: StickerSourceType) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val downloads by app.database.downloadDao().observeAll().collectAsState(initial = emptyList())

    var selectedFilter by remember { mutableStateOf(GalleryTypeFilter.ALL) }
    var selectedItem by remember { mutableStateOf<GalleryMediaItem?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<GalleryMediaItem?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }

    val rawItems = remember(downloads) {
        downloads.filter { it.status == DownloadStatus.COMPLETED.name }
            .flatMap { entity ->
                val uris = runCatching {
                    Json.decodeFromString<List<String>>(entity.savedUrisJson)
                }.getOrDefault(emptyList())
                val platform = runCatching {
                    SocialPlatform.valueOf(entity.platform)
                }.getOrDefault(SocialPlatform.GENERIC)
                uris.mapIndexed { idx, uriStr ->
                    val label = if (uris.size > 1) "${entity.title} (${idx + 1})" else entity.title
                    GalleryMediaItem(
                        downloadId = entity.id,
                        uriString = uriStr,
                        title = label,
                        platform = platform,
                        mimeType = entity.primaryMimeType,
                        mediaType = GalleryItemMapper.inferMediaType(
                            mimeType = entity.primaryMimeType,
                            modeName = entity.mode,
                            uriString = uriStr
                        ),
                        createdAt = entity.createdAt
                    )
                }
            }
    }

    var availableItems by remember { mutableStateOf<List<GalleryMediaItem>>(emptyList()) }
    LaunchedEffect(rawItems, refreshKey) {
        availableItems = rawItems.filter { item ->
            MediaGalleryHelper.exists(context, item.uriString)
        }
    }

    val filteredItems = remember(availableItems, selectedFilter) {
        GalleryItemMapper.filter(availableItems, selectedFilter)
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp)
    ) {
        Column {
            Text(
                text = "Galeria",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${availableItems.size} itens disponíveis no aparelho",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GalleryTypeFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label) },
                    colors = chipColors
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (filteredItems.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Nenhuma mídia por aqui",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Os vídeos, GIFs, imagens e áudios baixados aparecerão aqui com player embutido e compartilhamento rápido.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(filteredItems, key = { it.uriString }) { item ->
                    GalleryTileCard(
                        item = item,
                        onClick = { selectedItem = item },
                        onShare = { MediaGalleryHelper.shareMedia(context, item.uriString, item.mimeType) }
                    )
                }
            }
        }
    }

    selectedItem?.let { item ->
        GalleryPreviewDialog(
            item = item,
            onDismiss = { selectedItem = null },
            onShare = { MediaGalleryHelper.shareMedia(context, item.uriString, item.mimeType) },
            onOpen = { MediaGalleryHelper.openMedia(context, item.uriString, item.mimeType) },
            onDelete = { pendingDeleteItem = item },
            onCreateSticker = {
                selectedItem = null
                onCreateSticker(
                    item.uriString,
                    StickerSourceType.resolve(
                        hint = StickerSourceType.fromMediaItemType(item.mediaType),
                        detectedMimeType = item.mimeType,
                        uriString = item.uriString
                    )
                )
            }
        )
    }

    pendingDeleteItem?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            title = { Text("Excluir mídia?") },
            text = { Text("O arquivo será removido do aparelho, mas o link continuará salvo no Histórico.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val removed = MediaGalleryHelper.deleteMedia(context, target.uriString)
                            pendingDeleteItem = null
                            selectedItem = null
                            refreshKey++
                            Toast.makeText(
                                context,
                                if (removed) "Mídia excluída" else "Não foi possível excluir do MediaStore",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteItem = null }) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun GalleryTileCard(
    item: GalleryMediaItem,
    onClick: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    val brandColor = remember(item.platform) { platformBrandColor(item.platform) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                contentAlignment = Alignment.Center
            ) {
                when (item.mediaType) {
                    MediaItemType.IMAGE,
                    MediaItemType.GIF -> {
                        AsyncImage(
                            model = Uri.parse(item.uriString),
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    MediaItemType.VIDEO -> {
                        val thumb by produceState<Bitmap?>(initialValue = null, item.uriString) {
                            value = MediaGalleryHelper.loadVideoThumbnail(context, item.uriString)
                        }
                        if (thumb != null) {
                            Image(
                                bitmap = thumb!!.asImageBitmap(),
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.55f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.PlayCircle,
                                    contentDescription = "Vídeo",
                                    tint = Color.White,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                        }
                    }

                    MediaItemType.AUDIO -> {
                        Icon(
                            Icons.Default.MusicNote,
                            contentDescription = "Áudio",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = item.mediaType.folderName,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(30.dp)
                ) {
                    IconButton(onClick = onShare, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Compartilhar",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(brandColor)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun GalleryPreviewDialog(
    item: GalleryMediaItem,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onCreateSticker: () -> Unit
) {
    var isFullscreen by remember(item.uriString) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        if (isFullscreen && item.mediaType == MediaItemType.VIDEO) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                EmbeddedVideoPlayer(
                    uriString = item.uriString,
                    isFullscreen = true,
                    onToggleFullscreen = { isFullscreen = false },
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .size(36.dp)
                ) {
                    IconButton(onClick = onDismiss, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Fechar",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.platform.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Fechar")
                        }
                    }

                    when (item.mediaType) {
                        MediaItemType.VIDEO -> {
                            EmbeddedVideoPlayer(
                                uriString = item.uriString,
                                isFullscreen = false,
                                onToggleFullscreen = { isFullscreen = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }

                        MediaItemType.AUDIO -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                EmbeddedAudioPlayer(
                                    uriString = item.uriString,
                                    title = item.title
                                )
                            }
                        }

                        MediaItemType.IMAGE,
                        MediaItemType.GIF -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(300.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                contentAlignment = Alignment.Center
                            ) {
                                AsyncImage(
                                    model = Uri.parse(item.uriString),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onShare,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Compartilhar")
                        }
                        OutlinedButton(
                            onClick = onOpen,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Abrir")
                        }
                    }

                    if (item.mediaType != MediaItemType.AUDIO) {
                        OutlinedButton(
                            onClick = onCreateSticker,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Criar Figurinha WhatsApp")
                        }
                    }

                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Excluir do aparelho", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}