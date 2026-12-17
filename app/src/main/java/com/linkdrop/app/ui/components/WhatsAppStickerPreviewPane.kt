package com.linkdrop.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.linkdrop.app.data.db.StickerPackEntity
import com.linkdrop.app.stickers.GeneratedStickerPreview
import com.linkdrop.app.stickers.StickerPackCategory
import com.linkdrop.app.stickers.StickerValidation
import java.io.File
import java.util.Locale

@Composable
fun WhatsAppStickerPreviewPane(
    preview: GeneratedStickerPreview,
    targetFps: Int,
    compatiblePacks: List<StickerPackEntity>,
    selectedPackId: String?,
    isBusy: Boolean,
    onSelectPack: (String) -> Unit,
    onCreateNewPack: () -> Unit,
    onChangeFps: (Int) -> Unit,
    onBackToEdit: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    var whatsappDarkChat by remember { mutableStateOf(true) }
    val chatBg = if (whatsappDarkChat) Color(0xFF0B141A) else Color(0xFFEFEAE2)
    val bubbleBg = if (whatsappDarkChat) Color(0xFF202C33) else Color(0xFFFFFFFF)
    val bubbleText = if (whatsappDarkChat) Color(0xFFE9EDEF) else Color(0xFF111B21)

    val soundPlayer = rememberStickerSoundPlayer()
    val soundFile = remember(preview.soundFilePath) { preview.soundFilePath?.let(::File) }
    val isPlayingSound = soundFile != null && soundPlayer.isPlayingKey(soundFile.absolutePath)

    LaunchedEffect(preview.soundFilePath) {
        soundPlayer.stop()
    }

    val limitBytes = if (preview.isAnimated) {
        StickerValidation.MAX_ANIMATED_BYTES
    } else {
        StickerValidation.MAX_STATIC_BYTES
    }
    val sizeKb = preview.fileSizeBytes / 1024L
    val limitKb = limitBytes / 1024L
    val fitsLimit = preview.fileSizeBytes <= limitBytes

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (fitsLimit) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.errorContainer
                ) {
                    val specInfo = if (preview.isAnimated) {
                        "${preview.usedFps}fps · q${preview.usedQuality}"
                    } else {
                        "q${preview.usedQuality}"
                    }
                    Text(
                        text = "$sizeKb KB / $limitKb KB ${if (fitsLimit) "✓" else "⚠"} ($specInfo)",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (fitsLimit) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                if (preview.hasSound) {
                    val soundKb = (preview.soundFileSizeBytes / 1024L).coerceAtLeast(1L)
                    val soundLimitKb = StickerValidation.MAX_SOUND_BYTES / 1024L
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Som: $soundKb KB / $soundLimitKb KB ✓",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            OutlinedButton(onClick = { whatsappDarkChat = !whatsappDarkChat }) {
                Icon(
                    if (whatsappDarkChat) Icons.Default.LightMode else Icons.Default.DarkMode,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (whatsappDarkChat) "Claro" else "Escuro")
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(chatBg)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bubbleBg
                ) {
                    Text(
                        text = "Manda aquela figurinha nova 😂",
                        color = bubbleText,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.End),
                    horizontalAlignment = Alignment.End
                ) {
                    Box(
                        modifier = if (soundFile != null) {
                            Modifier.clickable { soundPlayer.playOrToggle(soundFile) }
                        } else {
                            Modifier
                        }
                    ) {
                        AsyncImage(
                            model = File(preview.filePath),
                            contentDescription = if (soundFile != null) {
                                "Figurinha WebP com som (toque para ouvir)"
                            } else {
                                "Figurinha WebP"
                            },
                            modifier = Modifier.size(156.dp),
                            contentScale = ContentScale.Fit
                        )
                        if (soundFile != null) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isPlayingSound) {
                                        Icons.Default.Stop
                                    } else {
                                        Icons.AutoMirrored.Filled.VolumeUp
                                    },
                                    contentDescription = if (isPlayingSound) "Parar som" else "Ouvir som",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(6.dp)
                                        .size(18.dp)
                                )
                            }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (soundFile != null) "Toque para ouvir · Agora" else "Agora",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (whatsappDarkChat) Color(0xFF8696A0) else Color(0xFF667781)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.DoneAll,
                            contentDescription = null,
                            tint = Color(0xFF53BDEB),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        if (soundFile != null) {
            val durLabel = String.format(
                Locale.US,
                "%.1fs",
                (preview.soundDurationMs / 1000f).coerceAtLeast(0.1f)
            )
            OutlinedButton(
                onClick = { soundPlayer.playOrToggle(soundFile) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = if (isPlayingSound) {
                        Icons.Default.Stop
                    } else {
                        Icons.AutoMirrored.Filled.VolumeUp
                    },
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isPlayingSound) "Parar som" else "Ouvir som da figurinha ($durLabel)")
            }
        }

        if (preview.isAnimated) {
            Text("Ajuste rápido de FPS (regenerar prévia)", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 12, 15, 18).forEach { fps ->
                    FilterChip(
                        selected = targetFps == fps,
                        onClick = { onChangeFps(fps) },
                        enabled = !isBusy,
                        label = { Text("$fps fps") },
                        colors = chipColors
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Salvar no pacote", style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = onCreateNewPack) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Novo pacote")
            }
        }

        if (compatiblePacks.isEmpty()) {
            val categoryLabel = StickerPackCategory.of(preview.isAnimated, preview.hasSound).label.lowercase()
            Text(
                text = "Nenhum pacote $categoryLabel criado ainda. Toque em 'Novo pacote' acima.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                compatiblePacks.forEach { pack ->
                    FilterChip(
                        selected = selectedPackId == pack.id,
                        onClick = { onSelectPack(pack.id) },
                        label = { Text(pack.name) },
                        colors = chipColors
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onBackToEdit,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Editar")
            }

            Button(
                onClick = onSave,
                enabled = !isBusy,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (isBusy) "Processando..." else "Salvar")
            }
        }
    }
}