package com.linkdrop.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.db.DownloadEntity
import com.linkdrop.app.data.storage.MediaGalleryHelper
import com.linkdrop.app.domain.HistoryEntry
import com.linkdrop.app.domain.HistoryFilter
import com.linkdrop.app.domain.HistoryStatusFilter
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.SocialPlatform
import com.linkdrop.app.ui.components.DownloadThumbnail
import com.linkdrop.app.ui.theme.platformBrandColor
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(app: LinkDropApplication) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val downloads by app.database.downloadDao().observeAll().collectAsState(initial = emptyList())

    var query by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf(HistoryStatusFilter.ALL) }
    var platformFilter by remember { mutableStateOf<SocialPlatform?>(null) }

    val entitiesById = remember(downloads) { downloads.associateBy { it.id } }

    val availablePlatforms = remember(downloads) {
        downloads.mapNotNull { runCatching { SocialPlatform.valueOf(it.platform) }.getOrNull() }
            .distinct()
    }

    val filteredEntries = remember(downloads, query, statusFilter, platformFilter) {
        val entries = downloads.map { entity ->
            HistoryEntry(
                id = entity.id,
                title = entity.title,
                url = entity.url,
                platform = runCatching { SocialPlatform.valueOf(entity.platform) }.getOrDefault(SocialPlatform.GENERIC),
                status = runCatching { DownloadStatus.valueOf(entity.status) }.getOrDefault(DownloadStatus.QUEUED)
            )
        }
        HistoryFilter.filter(entries, query, statusFilter, platformFilter)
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Histórico (${filteredEntries.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (downloads.isNotEmpty()) {
                TextButton(onClick = { app.queueManager.clearFinished() }) {
                    Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Limpar finalizados")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Buscar por título, link ou rede...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HistoryStatusFilter.entries.forEach { filter ->
                FilterChip(
                    selected = statusFilter == filter,
                    onClick = { statusFilter = filter },
                    label = { Text(filter.label) },
                    colors = chipColors
                )
            }
        }

        if (availablePlatforms.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = platformFilter == null,
                    onClick = { platformFilter = null },
                    label = { Text("Todas redes") },
                    colors = chipColors
                )
                availablePlatforms.forEach { platform ->
                    FilterChip(
                        selected = platformFilter == platform,
                        onClick = { platformFilter = if (platformFilter == platform) null else platform },
                        label = { Text(platform.displayName) },
                        colors = chipColors
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredEntries.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Nenhum registro encontrado",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Tente limpar os filtros ou faça um novo download na aba Início.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredEntries, key = { it.id }) { entry ->
                    val entity = entitiesById[entry.id] ?: return@items
                    HistoryItemCard(
                        entity = entity,
                        platform = entry.platform,
                        status = entry.status,
                        onCopyLink = {
                            clipboard.setText(AnnotatedString(entity.url))
                            Toast.makeText(context, "Link copiado", Toast.LENGTH_SHORT).show()
                        },
                        onRedownload = {
                            app.queueManager.retry(entity.id)
                            Toast.makeText(context, "Reenfileirado", Toast.LENGTH_SHORT).show()
                        },
                        onOpen = { uriStr ->
                            MediaGalleryHelper.openMedia(context, uriStr, entity.primaryMimeType)
                        },
                        onOpenLink = {
                            MediaGalleryHelper.openUrl(context, entity.url)
                        },
                        onDelete = { app.queueManager.delete(entity.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryItemCard(
    entity: DownloadEntity,
    platform: SocialPlatform,
    status: DownloadStatus,
    onCopyLink: () -> Unit,
    onRedownload: () -> Unit,
    onOpen: (String) -> Unit,
    onOpenLink: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(entity.createdAt) {
        SimpleDateFormat("dd/MM · HH:mm", Locale.getDefault()).format(Date(entity.createdAt))
    }
    val savedUris = remember(entity.savedUrisJson) {
        runCatching { Json.decodeFromString<List<String>>(entity.savedUrisJson) }.getOrDefault(emptyList())
    }
    val brandColor = remember(platform) { platformBrandColor(platform) }
    val isFailedOrCancelled = status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(brandColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${platform.displayName} · $dateLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest
                ) {
                    Text(
                        text = status.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == DownloadStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DownloadThumbnail(
                    thumbnailUrl = entity.thumbnailUrl,
                    savedUris = savedUris,
                    primaryMimeType = entity.primaryMimeType,
                    modeName = entity.mode,
                    platform = platform,
                    modifier = Modifier.size(56.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = entity.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = entity.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isFailedOrCancelled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textDecoration = if (isFailedOrCancelled) {
                            TextDecoration.Underline
                        } else {
                            TextDecoration.None
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = onOpenLink)
                    )

                    if (status == DownloadStatus.FAILED && !entity.errorMessage.isNullOrBlank()) {
                        Text(
                            text = entity.errorMessage,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isFailedOrCancelled) {
                    TextButton(onClick = onOpenLink) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Abrir link")
                    }
                }
                IconButton(onClick = onCopyLink) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar link")
                }
                IconButton(onClick = onRedownload) {
                    Icon(Icons.Default.Refresh, contentDescription = "Baixar novamente")
                }
                if (status == DownloadStatus.COMPLETED && savedUris.isNotEmpty()) {
                    IconButton(onClick = { onOpen(savedUris.first()) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Abrir")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Remover")
                }
            }
        }
    }
}