package com.linkdrop.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.data.db.DownloadEntity
import com.linkdrop.app.data.prefs.UserSettings
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.SocialPlatform
import com.linkdrop.app.ui.components.QuickDownloadSheet
import kotlinx.serialization.json.Json

@Composable
fun HomeScreen(app: LinkDropApplication) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val downloads by app.database.downloadDao().observeAll().collectAsState(initial = emptyList())
    val settings by app.preferences.settingsFlow.collectAsState(initial = UserSettings())

    var rawInput by remember { mutableStateOf("") }
    var sheetUrls by remember { mutableStateOf<List<String>?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 16.dp)
    ) {
        Text(
            text = "LinkDrop",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Cole um ou vários links abaixo, ou compartilhe direto de qualquer rede social.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = rawInput,
            onValueChange = { rawInput = it },
            label = { Text("Link(s) da rede social") },
            placeholder = { Text("https://www.instagram.com/reel/...") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val clipText = clipboard.getText()?.text.orEmpty()
                    if (clipText.isNotBlank()) {
                        rawInput = clipText
                    } else {
                        Toast.makeText(context, "Área de transferência vazia", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Colar")
            }

            Button(
                onClick = {
                    val urls = UrlParser.extractUrls(rawInput)
                    if (urls.isEmpty()) {
                        Toast.makeText(context, "Nenhum link HTTP/HTTPS válido encontrado", Toast.LENGTH_SHORT).show()
                    } else if (settings.instantDownloadEnabled) {
                        app.queueManager.enqueueUrls(urls, settings.toDefaultOptions())
                        rawInput = ""
                        Toast.makeText(context, "Adicionado à fila", Toast.LENGTH_SHORT).show()
                    } else {
                        sheetUrls = urls
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.padding(horizontal = 4.dp))
                Text("Baixar")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Fila e histórico (${downloads.size})",
                style = MaterialTheme.typography.titleMedium
            )
            if (downloads.any { runCatching { DownloadStatus.valueOf(it.status).isTerminal }.getOrDefault(false) }) {
                TextButton(onClick = { app.queueManager.clearFinished() }) {
                    Icon(Icons.Default.ClearAll, contentDescription = null)
                    Spacer(modifier = Modifier.padding(horizontal = 2.dp))
                    Text("Limpar finalizados")
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(downloads, key = { it.id }) { item ->
                DownloadCard(
                    item = item,
                    onPause = { app.queueManager.pause(item.id) },
                    onCancel = { app.queueManager.cancel(item.id) },
                    onRetry = { app.queueManager.retry(item.id) },
                    onDelete = { app.queueManager.delete(item.id) },
                    onOpen = { uriString, mimeType ->
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(Uri.parse(uriString), mimeType.ifBlank { "*/*" })
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(intent, "Abrir mídia"))
                        }.onFailure {
                            Toast.makeText(context, "Não foi possível abrir o arquivo", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    sheetUrls?.let { urls ->
        QuickDownloadSheet(
            urls = urls,
            initialOptions = settings.toDefaultOptions(),
            onDismiss = { sheetUrls = null },
            onConfirm = { chosen ->
                app.queueManager.enqueueUrls(urls, chosen)
                rawInput = ""
                sheetUrls = null
            }
        )
    }
}

@Composable
private fun DownloadCard(
    item: DownloadEntity,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onOpen: (String, String) -> Unit
) {
    val status = remember(item.status) {
        runCatching { DownloadStatus.valueOf(item.status) }.getOrDefault(DownloadStatus.QUEUED)
    }
    val platform = remember(item.platform) {
        runCatching { SocialPlatform.valueOf(item.platform) }.getOrDefault(SocialPlatform.GENERIC)
    }
    val savedUris = remember(item.savedUrisJson) {
        runCatching { Json.decodeFromString<List<String>>(item.savedUrisJson) }.getOrDefault(emptyList())
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                AssistChip(
                    onClick = {},
                    label = { Text("${platform.displayName} · ${status.label}") }
                )
            }

            if (status.isActive) {
                LinearProgressIndicator(
                    progress = { (item.progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val subtitle = item.errorMessage?.takeIf { status == DownloadStatus.FAILED }
                ?: item.statusDetail.ifBlank { item.url }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (status == DownloadStatus.FAILED) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                if (status.isActive) {
                    IconButton(onClick = onPause) {
                        Icon(Icons.Default.Pause, contentDescription = "Pausar")
                    }
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.Stop, contentDescription = "Cancelar")
                    }
                }
                if (status == DownloadStatus.FAILED || status == DownloadStatus.PAUSED || status == DownloadStatus.CANCELLED) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Default.Refresh, contentDescription = "Tentar novamente")
                    }
                }
                if (status == DownloadStatus.COMPLETED && savedUris.isNotEmpty()) {
                    IconButton(onClick = { onOpen(savedUris.first(), item.primaryMimeType) }) {
                        Icon(Icons.Default.OpenInNew, contentDescription = "Abrir")
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Remover")
                }
            }
        }
    }
}