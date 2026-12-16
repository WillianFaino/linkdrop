package com.linkdrop.app.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.AudioFormat
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.GifPreset
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.VideoQuality

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDownloadSheet(
    urls: List<String>,
    initialOptions: DownloadOptions,
    onDismiss: () -> Unit,
    onConfirm: (DownloadOptions) -> Unit,
    onQueueOnly: (DownloadOptions) -> Unit = onConfirm
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var options by remember(initialOptions) { mutableStateOf(initialOptions) }
    val primaryUrl = urls.firstOrNull().orEmpty()
    val platform = remember(primaryUrl) { UrlParser.detectPlatform(primaryUrl) }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (urls.size > 1) "Baixar ${urls.size} links" else "Baixar mídia",
                    style = MaterialTheme.typography.titleLarge
                )
                AssistChip(
                    onClick = {},
                    label = { Text(platform.displayName) }
                )
            }

            Text(
                text = primaryUrl,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text("Formato", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MediaMode.entries.forEach { mode ->
                    FilterChip(
                        selected = options.mode == mode,
                        onClick = { options = options.copy(mode = mode) },
                        label = { Text(mode.label) },
                        colors = chipColors
                    )
                }
            }

            when (options.mode) {
                MediaMode.AUTO,
                MediaMode.VIDEO -> {
                    Text("Qualidade de vídeo", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        VideoQuality.entries.forEach { quality ->
                            FilterChip(
                                selected = options.videoQuality == quality,
                                onClick = { options = options.copy(videoQuality = quality) },
                                label = { Text(quality.label) },
                                colors = chipColors
                            )
                        }
                    }
                }

                MediaMode.AUDIO -> {
                    Text("Formato de áudio", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioFormat.entries.forEach { format ->
                            FilterChip(
                                selected = options.audioFormat == format,
                                onClick = { options = options.copy(audioFormat = format) },
                                label = { Text(format.label) },
                                colors = chipColors
                            )
                        }
                    }
                }

                MediaMode.GIF -> {
                    Text("Preset de GIF (paleta otimizada)", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GifPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = options.gifPreset == preset,
                                onClick = { options = options.copy(gifPreset = preset) },
                                label = { Text(preset.label) },
                                colors = chipColors
                            )
                        }
                    }
                }

                MediaMode.IMAGE_CAROUSEL -> {
                    Text(
                        text = "Extrai imagens e carrosséis em resolução máxima usando cookies locais.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (options.mode != MediaMode.IMAGE_CAROUSEL) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Permitir baixar playlist inteira",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Switch(
                        checked = options.allowPlaylist,
                        onCheckedChange = { options = options.copy(allowPlaylist = it) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onQueueOnly(options) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Na fila")
                }

                Button(
                    onClick = { onConfirm(options) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Baixar agora")
                }
            }
        }
    }
}