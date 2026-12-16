package com.linkdrop.app.ui.screens

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.linkdrop.app.BuildConfig
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.R
import com.linkdrop.app.data.db.DownloadEntity
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.data.storage.MediaGalleryHelper
import com.linkdrop.app.domain.ClipboardLinkTracker
import com.linkdrop.app.domain.QueueScheduler
import com.linkdrop.app.domain.QueueSnapshotItem
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.SocialPlatform
import com.linkdrop.app.overlay.FloatingBubbleService
import com.linkdrop.app.ui.components.DownloadThumbnail
import com.linkdrop.app.ui.components.QuickDownloadSheet
import com.linkdrop.app.ui.theme.platformBrandColor
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

@Composable
fun HomeScreen(app: LinkDropApplication) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val downloads by app.database.downloadDao().observeAll().collectAsState(initial = emptyList())
    val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())
    val bubbleRunning by FloatingBubbleService.isRunning.collectAsState()

    var rawInput by remember { mutableStateOf("") }
    var sheetUrls by remember { mutableStateOf<List<String>?>(null) }
    var detectedClipboardUrl by remember { mutableStateOf<String?>(null) }

    val queueSummary = remember(downloads) {
        val snapshots = downloads.map {
            QueueSnapshotItem(
                id = it.id,
                status = runCatching { DownloadStatus.valueOf(it.status) }.getOrDefault(DownloadStatus.WAITING),
                priority = it.priority,
                createdAt = it.createdAt
            )
        }
        QueueScheduler.summarize(snapshots)
    }

    val queueItems = remember(downloads) {
        downloads.filter { entity ->
            val st = runCatching { DownloadStatus.valueOf(entity.status) }.getOrDefault(DownloadStatus.WAITING)
            st != DownloadStatus.COMPLETED || System.currentTimeMillis() - entity.updatedAt < 300_000L
        }
    }

    DisposableEffect(lifecycleOwner, settings.autoOpenClipboardSheet, settings.instantDownloadEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val cm = context.getSystemService(ClipboardManager::class.java)
                val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                val candidate = ClipboardLinkTracker.extractCandidate(clipText)
                if (candidate != null) {
                    if (settings.autoOpenClipboardSheet) {
                        ClipboardLinkTracker.markHandled(candidate)
                        if (settings.instantDownloadEnabled) {
                            app.queueManager.enqueueUrls(listOf(candidate), settings.toDefaultOptions(), startImmediately = true)
                            Toast.makeText(context, "Download iniciado automaticamente", Toast.LENGTH_SHORT).show()
                        } else {
                            sheetUrls = listOf(candidate)
                        }
                        detectedClipboardUrl = null
                    } else {
                        detectedClipboardUrl = candidate
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_tile_linkdrop),
                            contentDescription = "LinkDrop",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(text = "LinkDrop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            FilterChip(
                selected = bubbleRunning,
                onClick = {
                    if (bubbleRunning) {
                        FloatingBubbleService.stop(context)
                    } else if (Settings.canDrawOverlays(context)) {
                        FloatingBubbleService.start(context)
                    } else {
                        Toast.makeText(context, "Autorize 'Sobrepor a outros apps' para usar a bolinha", Toast.LENGTH_LONG).show()
                        context.startActivity(
                            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        )
                    }
                },
                leadingIcon = { Icon(Icons.Default.BubbleChart, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(if (bubbleRunning) "Bolinha ON" else "Bolinha") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        detectedClipboardUrl?.let { clipUrl ->
            ClipboardDetectedBanner(
                url = clipUrl,
                onDownload = {
                    ClipboardLinkTracker.markHandled(clipUrl)
                    detectedClipboardUrl = null
                    if (settings.instantDownloadEnabled) {
                        app.queueManager.enqueueUrls(listOf(clipUrl), settings.toDefaultOptions(), startImmediately = true)
                    } else {
                        sheetUrls = listOf(clipUrl)
                    }
                },
                onDismiss = {
                    ClipboardLinkTracker.dismiss(clipUrl)
                    detectedClipboardUrl = null
                }
            )
            Spacer(modifier = Modifier.height(10.dp))
        }

        OutlinedTextField(
            value = rawInput,
            onValueChange = { rawInput = it },
            label = { Text("Link(s) da rede social") },
            placeholder = { Text("https://www.instagram.com/reel/...") },
            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
            maxLines = 3,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    val clipText = clipboard.getText()?.text.orEmpty()
                    if (clipText.isNotBlank()) rawInput = clipText
                    else Toast.makeText(context, "Área de transferência vazia", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Colar")
            }

            Button(
                onClick = {
                    val urls = UrlParser.extractUrls(rawInput)
                    if (urls.isEmpty()) {
                        Toast.makeText(context, "Nenhum link HTTP/HTTPS válido encontrado", Toast.LENGTH_SHORT).show()
                    } else if (settings.instantDownloadEnabled) {
                        app.queueManager.enqueueUrls(urls, settings.toDefaultOptions(), startImmediately = true)
                        rawInput = ""
                        Toast.makeText(context, "Adicionado à fila", Toast.LENGTH_SHORT).show()
                    } else {
                        sheetUrls = urls
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Baixar")
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (queueItems.isNotEmpty() || queueSummary.waitingCount > 0 || queueSummary.failedCount > 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = queueSummary.formatBanner(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        FilterChip(
                            selected = settings.wifiOnlyQueue,
                            onClick = {
                                scope.launch {
                                    app.preferences.setWifiOnlyQueue(!settings.wifiOnlyQueue)
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Só Wi-Fi") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        )
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { app.queueManager.startQueue() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Iniciar fila")
                        }
                        OutlinedButton(
                            onClick = { app.queueManager.pauseAll() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Pausar")
                        }
                    }

                    if (queueSummary.failedCount > 0) {
                        TextButton(
                            onClick = { app.queueManager.retryAllFailed() },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Retentar falhos (${queueSummary.failedCount})")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fila de downloads (${queueItems.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (queueItems.any { runCatching { DownloadStatus.valueOf(it.status).isTerminal }.getOrDefault(false) }) {
                TextButton(onClick = { app.queueManager.clearFinished() }) {
                    Icon(Icons.Default.ClearAll, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Limpar")
                }
            }
        }

        if (queueItems.isEmpty()) {
            EmptyQueueCard(modifier = Modifier.padding(top = 8.dp))
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(queueItems, key = { it.id }) { item ->
                    DownloadCard(
                        item = item,
                        onPrioritize = { app.queueManager.prioritize(item.id) },
                        onPause = { app.queueManager.pause(item.id) },
                        onCancel = { app.queueManager.cancel(item.id) },
                        onRetry = { app.queueManager.retry(item.id) },
                        onDelete = { app.queueManager.delete(item.id) },
                        onOpenSourceUrl = { MediaGalleryHelper.openUrl(context, item.url) },
                        onOpen = { uriString, mimeType ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(uriString), mimeType.ifBlank { "*/*" })
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Abrir mídia"))
                            }
                        }
                    )
                }
            }
        }
    }

    sheetUrls?.let { urls ->
        QuickDownloadSheet(
            urls = urls,
            initialOptions = settings.toDefaultOptions(),
            previewFetcher = app.linkPreviewFetcher,
            onDismiss = { sheetUrls = null },
            onConfirm = { chosen, previews ->
                urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                app.queueManager.enqueueUrls(
                    urls = urls,
                    options = chosen,
                    startImmediately = true,
                    previewsByUrl = previews
                )
                rawInput = ""
                sheetUrls = null
            },
            onQueueOnly = { chosen, previews ->
                urls.firstOrNull()?.let { ClipboardLinkTracker.markHandled(it) }
                app.queueManager.enqueueUrls(
                    urls = urls,
                    options = chosen,
                    startImmediately = false,
                    previewsByUrl = previews
                )
                rawInput = ""
                sheetUrls = null
                Toast.makeText(context, "Adicionado à fila", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun ClipboardDetectedBanner(url: String, onDownload: () -> Unit, onDismiss: () -> Unit) {
    val platform = remember(url) { UrlParser.detectPlatform(url) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Link copiado · ${platform.displayName}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                IconButton(onClick = onDismiss, modifier = Modifier.size(24.dp)) { Icon(Icons.Default.Close, contentDescription = "Dispensar", modifier = Modifier.size(16.dp)) }
            }
            Text(url, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Button(onClick = onDownload, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Baixar ou enfileirar")
            }
        }
    }
}

@Composable
private fun EmptyQueueCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Fila vazia", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                text = "• Compartilhe links pro LinkDrop ou ligue a Bolinha flutuante no topo.\n• Concluídos antigos ficam salvos na aba Histórico.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DownloadCard(
    item: DownloadEntity,
    onPrioritize: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpenSourceUrl: () -> Unit,
    onOpen: (String, String) -> Unit
) {
    val status = remember(item.status) { runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.WAITING) }
    val platform = remember(item.platform) { runCatching { SocialPlatform.valueOf(item.platform) }.getOrDefault(SocialPlatform.GENERIC) }
    val savedUris = remember(item.savedUrisJson) { runCatching { Json.decodeFromString<List<String>>(item.savedUrisJson) }.getOrDefault(emptyList()) }
    val brandColor = remember(platform) { platformBrandColor(platform) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(brandColor))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(platform.displayName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (status == DownloadStatus.COMPLETED) {
                    Icon(Icons.Default.CheckCircle, contentDescription = "Concluído", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                } else {
                    Surface(shape = RoundedCornerShape(6.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                        val badgeText = if (status.isActive && item.progress > 0f) "${status.label} · ${item.progress.toInt()}%" else status.label
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DownloadThumbnail(
                    thumbnailUrl = item.thumbnailUrl,
                    savedUris = savedUris,
                    primaryMimeType = item.primaryMimeType,
                    modeName = item.mode,
                    platform = platform,
                    modifier = Modifier.size(60.dp)
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)

                    if (status.isActive) {
                        LinearProgressIndicator(
                            progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp))
                        )
                    }

                    val subtitle = item.errorMessage?.takeIf { status == DownloadStatus.FAILED } ?: item.statusDetail.ifBlank { item.url }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (status == DownloadStatus.WAITING) {
                    TextButton(onClick = onPrioritize) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Priorizar")
                    }
                }
                if (status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED) {
                    TextButton(onClick = onOpenSourceUrl) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Abrir link")
                    }
                }
                if (status.isActive) {
                    IconButton(onClick = onPause) { Icon(Icons.Default.Pause, contentDescription = "Pausar") }
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Stop, contentDescription = "Cancelar") }
                }
                if (status == DownloadStatus.FAILED || status == DownloadStatus.PAUSED || status == DownloadStatus.CANCELLED) {
                    IconButton(onClick = onRetry) { Icon(Icons.Default.Refresh, contentDescription = "Tentar novamente") }
                }
                if (status == DownloadStatus.COMPLETED && savedUris.isNotEmpty()) {
                    IconButton(onClick = { onOpen(savedUris.first(), item.primaryMimeType) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Abrir")
                    }
                }
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "Remover") }
            }
        }
    }
}