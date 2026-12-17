package com.linkdrop.app.ui.screens

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Preview
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.linkdrop.app.LinkDropApplication
import com.linkdrop.app.stickers.GeneratedStickerPreview
import com.linkdrop.app.stickers.GifMetadataParser
import com.linkdrop.app.stickers.StickerCropMode
import com.linkdrop.app.stickers.StickerEditConfig
import com.linkdrop.app.stickers.StickerPackCategory
import com.linkdrop.app.stickers.StickerShape
import com.linkdrop.app.stickers.StickerSoundSource
import com.linkdrop.app.stickers.StickerSourceType
import com.linkdrop.app.stickers.StickerTextPosition
import com.linkdrop.app.stickers.StickerValidation
import com.linkdrop.app.ui.components.MediaPlayerUiUtils
import com.linkdrop.app.ui.components.WhatsAppStickerPreviewPane
import com.linkdrop.app.ui.components.rememberStickerSoundPlayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerEditorScreen(
    app: LinkDropApplication,
    sourceUriString: String,
    sourceType: StickerSourceType,
    preselectedPackId: String?,
    onBack: () -> Unit,
    onSavedToPack: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sourceUri = remember(sourceUriString) { Uri.parse(sourceUriString) }
    val resolvedSourceType = remember(sourceUriString, sourceType) {
        StickerSourceType.resolve(
            hint = sourceType,
            detectedMimeType = runCatching { context.contentResolver.getType(sourceUri) }.getOrNull(),
            uriString = sourceUriString
        )
    }
    val allPacks by app.stickerPackRepository.observeAllPacks().collectAsState(initial = emptyList())

    var totalDurationMs by remember(sourceUriString, resolvedSourceType) {
        mutableStateOf(if (resolvedSourceType == StickerSourceType.VIDEO) 10_000L else 0L)
    }
    var videoHasAudio by remember(sourceUriString, resolvedSourceType) {
        mutableStateOf(false)
    }
    var previewVideoMuted by remember(sourceUriString) {
        mutableStateOf(true)
    }
    var externalAudioDurationMs by remember(sourceUriString) {
        mutableStateOf(0L)
    }
    var isDurationLoaded by remember(sourceUriString, resolvedSourceType) {
        mutableStateOf(resolvedSourceType == StickerSourceType.IMAGE)
    }
    LaunchedEffect(sourceUriString, resolvedSourceType) {
        when (resolvedSourceType) {
            StickerSourceType.VIDEO -> {
                val (durMs, hasAudio) = withContext(Dispatchers.IO) {
                    val r = MediaMetadataRetriever()
                    try {
                        r.setDataSource(context, sourceUri)
                        val dur = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 10_000L)
                            .coerceAtLeast(1_000L)
                        val audioFlag = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                        dur to audioFlag
                    } catch (_: Exception) {
                        10_000L to false
                    } finally {
                        runCatching { r.release() }
                    }
                }
                totalDurationMs = durMs
                videoHasAudio = hasAudio
                isDurationLoaded = true
            }

            StickerSourceType.GIF -> {
                totalDurationMs = withContext(Dispatchers.IO) {
                    GifMetadataParser.readMetadata(context, sourceUri)?.durationMs ?: 0L
                }
                videoHasAudio = false
                isDurationLoaded = true
            }

            StickerSourceType.IMAGE -> {
                totalDurationMs = 0L
                videoHasAudio = false
                isDurationLoaded = true
            }
        }
    }

    var config by remember(sourceUriString, resolvedSourceType) {
        mutableStateOf(
            StickerEditConfig(
                isAnimated = resolvedSourceType.supportsAnimation,
                startMs = 0L,
                endMs = when (resolvedSourceType) {
                    StickerSourceType.VIDEO -> 5_000L
                    StickerSourceType.GIF -> StickerValidation.MAX_DURATION_MS
                    StickerSourceType.IMAGE -> 0L
                },
                soundSource = StickerSoundSource.NONE
            )
        )
    }

    LaunchedEffect(totalDurationMs, isDurationLoaded, resolvedSourceType) {
        if (isDurationLoaded && resolvedSourceType.supportsAnimation) {
            if (totalDurationMs > 0L) {
                val defaultMaxEnd = if (resolvedSourceType == StickerSourceType.VIDEO) {
                    minOf(totalDurationMs, 5_000L)
                } else {
                    minOf(totalDurationMs, StickerValidation.MAX_DURATION_MS)
                }
                if (config.endMs > totalDurationMs || config.endMs <= config.startMs) {
                    val safeStart = config.startMs.coerceIn(
                        0L,
                        (totalDurationMs - StickerValidation.MIN_DURATION_MS).coerceAtLeast(0L)
                    )
                    config = config.copy(
                        startMs = safeStart,
                        endMs = defaultMaxEnd.coerceAtLeast(safeStart)
                    )
                }
            } else if (resolvedSourceType == StickerSourceType.GIF) {
                config = config.copy(startMs = 0L, endMs = 0L)
            }
        }
    }

    val staticFrameKey = if (!config.isAnimated && resolvedSourceType != StickerSourceType.IMAGE) {
        if (resolvedSourceType == StickerSourceType.VIDEO) config.startMs else 0L
    } else {
        -1L
    }
    val staticPreviewState by produceState<Pair<Boolean, Bitmap?>>(
        initialValue = false to null,
        sourceUriString,
        resolvedSourceType,
        staticFrameKey
    ) {
        if (staticFrameKey >= 0L) {
            value = false to null
            val bmp = app.stickerConverter.loadStaticPreviewBitmap(
                sourceUri = sourceUri,
                sourceType = resolvedSourceType,
                frameTimeMs = staticFrameKey
            )
            value = true to bmp
        } else {
            value = false to null
        }
    }

    var generatedPreview by remember { mutableStateOf<GeneratedStickerPreview?>(null) }
    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("Convertendo WebP 512×512...") }
    var conversionJob by remember { mutableStateOf<Job?>(null) }
    var selectedPackId by remember(preselectedPackId) { mutableStateOf(preselectedPackId) }
    var showNewPackDialog by remember { mutableStateOf(false) }

    val editorAudioPreviewPlayer = rememberStickerSoundPlayer()

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { pickedUri: Uri? ->
        if (pickedUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    pickedUri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            scope.launch {
                val (displayName, durMs) = withContext(Dispatchers.IO) {
                    val name = runCatching {
                        context.contentResolver.query(
                            pickedUri,
                            arrayOf(OpenableColumns.DISPLAY_NAME),
                            null,
                            null,
                            null
                        )?.use { cursor ->
                            if (cursor.moveToFirst()) cursor.getString(0) else null
                        }
                    }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Áudio selecionado"

                    val duration = runCatching {
                        val r = MediaMetadataRetriever()
                        try {
                            r.setDataSource(context, pickedUri)
                            r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 5_000L
                        } finally {
                            runCatching { r.release() }
                        }
                    }.getOrDefault(5_000L).coerceAtLeast(StickerValidation.MIN_DURATION_MS)

                    name to duration
                }
                externalAudioDurationMs = durMs
                previewVideoMuted = true
                editorAudioPreviewPlayer.stop()
                val maxInitialEnd = minOf(durMs, StickerValidation.MAX_SOUND_DURATION_MS)
                    .coerceAtLeast(StickerValidation.MIN_DURATION_MS)
                config = config.copy(
                    soundSource = StickerSoundSource.EXTERNAL_AUDIO,
                    externalAudioUri = pickedUri.toString(),
                    externalAudioName = displayName,
                    externalAudioStartMs = 0L,
                    externalAudioEndMs = minOf(maxInitialEnd, 5_000L)
                        .coerceAtLeast(StickerValidation.MIN_DURATION_MS)
                )
            }
        }
    }

    LaunchedEffect(generatedPreview, config.soundSource, config.externalAudioUri) {
        if (generatedPreview != null || config.soundSource == StickerSoundSource.NONE) {
            editorAudioPreviewPlayer.stop()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            conversionJob?.cancel()
        }
    }

    val effectiveIsAnimated = generatedPreview?.isAnimated ?: config.isAnimated
    val effectiveHasSound = generatedPreview?.hasSound ?: config.hasSound
    val compatiblePacks = remember(allPacks, effectiveIsAnimated, effectiveHasSound) {
        allPacks.filter { it.isAnimated == effectiveIsAnimated && it.hasSound == effectiveHasSound }
    }
    LaunchedEffect(compatiblePacks) {
        if (selectedPackId == null || compatiblePacks.none { it.id == selectedPackId }) {
            selectedPackId = compatiblePacks.firstOrNull()?.id
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    fun regeneratePreview(newConfig: StickerEditConfig) {
        conversionJob?.cancel()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val selfJob = coroutineContext[Job]
            isBusy = true
            busyMessage = "Preparando conversão..."
            try {
                generatedPreview = app.stickerConverter.generatePreview(
                    sourceUri = sourceUri,
                    sourceType = resolvedSourceType,
                    config = newConfig,
                    onProgress = { msg ->
                        scope.launch {
                            if (conversionJob === selfJob) {
                                busyMessage = msg
                            }
                        }
                    }
                )
            } catch (_: CancellationException) {
                // Conversão cancelada pelo usuário ou ao sair da tela.
            } catch (t: Throwable) {
                Toast.makeText(context, t.message ?: "Erro ao gerar figurinha", Toast.LENGTH_LONG).show()
            } finally {
                if (conversionJob === selfJob) {
                    conversionJob = null
                    isBusy = false
                }
            }
        }
        conversionJob = job
        job.start()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (generatedPreview == null) "Criar Figurinha" else "Prévia no WhatsApp") },
                navigationIcon = {
                    IconButton(onClick = { if (generatedPreview != null) generatedPreview = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        val preview = generatedPreview
        if (preview != null) {
            WhatsAppStickerPreviewPane(
                preview = preview,
                targetFps = config.targetFps,
                compatiblePacks = compatiblePacks,
                selectedPackId = selectedPackId,
                isBusy = isBusy,
                onSelectPack = { selectedPackId = it },
                onCreateNewPack = { showNewPackDialog = true },
                onChangeFps = { fps ->
                    config = config.copy(targetFps = fps)
                    regeneratePreview(config)
                },
                onBackToEdit = { generatedPreview = null },
                onSave = {
                    val packId = selectedPackId
                    if (packId == null) {
                        showNewPackDialog = true
                        return@WhatsAppStickerPreviewPane
                    }
                    isBusy = true
                    scope.launch {
                        runCatching {
                            app.stickerPackRepository.addStickerToPack(
                                packId = packId,
                                generatedWebpFile = File(preview.filePath),
                                isAnimated = preview.isAnimated,
                                generatedSoundFile = preview.soundFilePath?.let(::File)
                            )
                        }.onSuccess {
                            Toast.makeText(context, "Figurinha salva no pacote!", Toast.LENGTH_SHORT).show()
                            onSavedToPack(packId)
                        }.onFailure { err ->
                            Toast.makeText(context, err.message ?: "Erro ao salvar", Toast.LENGTH_LONG).show()
                        }
                        isBusy = false
                    }
                },
                modifier = Modifier.padding(padding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.74f)
                        .aspectRatio(1f)
                        .align(Alignment.CenterHorizontally)
                        .clip(
                            when (config.shape) {
                                StickerShape.SQUARE -> RoundedCornerShape(8.dp)
                                StickerShape.ROUNDED -> RoundedCornerShape(28.dp)
                                StickerShape.CIRCLE -> CircleShape
                            }
                        )
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val previewContentScale = if (config.cropMode == StickerCropMode.FILL_SQUARE) {
                        ContentScale.Crop
                    } else {
                        ContentScale.Fit
                    }
                    when {
                        resolvedSourceType == StickerSourceType.VIDEO && config.isAnimated -> {
                            LoopingTrimPreviewPlayer(
                                uri = sourceUri,
                                startMs = config.startMs,
                                endMs = config.endMs,
                                speed = config.speed,
                                muted = previewVideoMuted || config.soundSource == StickerSoundSource.EXTERNAL_AUDIO,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        resolvedSourceType == StickerSourceType.GIF && config.isAnimated -> {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(sourceUri)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = "Preview GIF animado",
                                contentScale = previewContentScale,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        resolvedSourceType == StickerSourceType.IMAGE -> {
                            AsyncImage(
                                model = sourceUri,
                                contentDescription = "Preview",
                                contentScale = previewContentScale,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        else -> {
                            val (loaded, staticBmp) = staticPreviewState
                            when {
                                staticBmp != null -> {
                                    Image(
                                        bitmap = staticBmp.asImageBitmap(),
                                        contentDescription = "Preview estática",
                                        contentScale = previewContentScale,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }

                                !loaded -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(28.dp),
                                        strokeWidth = 2.5.dp
                                    )
                                }

                                else -> {
                                    Text(
                                        text = "Não foi possível carregar a prévia estática",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (config.captionText.isNotBlank() && config.captionPosition != StickerTextPosition.NONE) {
                        Text(
                            text = config.captionText,
                            color = Color(config.captionTextColorArgb),
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .align(if (config.captionPosition == StickerTextPosition.TOP) Alignment.TopCenter else Alignment.BottomCenter)
                                .padding(10.dp)
                                .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (resolvedSourceType == StickerSourceType.VIDEO && config.isAnimated && videoHasAudio) {
                        val effectiveMuted = previewVideoMuted || config.soundSource == StickerSoundSource.EXTERNAL_AUDIO
                        IconButton(
                            onClick = { previewVideoMuted = !previewVideoMuted },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(36.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                        ) {
                            Icon(
                                imageVector = if (effectiveMuted) {
                                    Icons.AutoMirrored.Filled.VolumeOff
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (effectiveMuted) "Ativar som na prévia" else "Silenciar prévia",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (resolvedSourceType.supportsAnimation) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Figurinha animada", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = config.isAnimated,
                            onCheckedChange = { anim ->
                                config = config.copy(isAnimated = anim, removeBackground = if (anim) false else config.removeBackground)
                            }
                        )
                    }
                }

                val showTrimAndSpeedControls = (resolvedSourceType == StickerSourceType.VIDEO &&
                    (config.isAnimated || config.soundSource == StickerSoundSource.VIDEO)) ||
                    (resolvedSourceType == StickerSourceType.GIF && config.isAnimated)

                if (showTrimAndSpeedControls) {
                    if (totalDurationMs > StickerValidation.MIN_DURATION_MS) {
                        val maxSpan = (StickerValidation.MAX_DURATION_MS * config.speed).toLong()
                            .coerceIn(StickerValidation.MIN_DURATION_MS, totalDurationMs)
                        val safeStart = config.startMs.coerceIn(0L, totalDurationMs)
                        val safeEnd = config.endMs.coerceIn(safeStart, totalDurationMs)
                        val effMs = StickerValidation.effectiveDurationMs(safeStart, safeEnd, config.speed)
                        val isSweetSpot = effMs in StickerValidation.RECOMMENDED_MIN_MS..StickerValidation.RECOMMENDED_MAX_MS
                        val effLabel = String.format(Locale.US, "%.1fs", effMs / 1000f)
                        Text(
                            text = "Trecho: ${MediaPlayerUiUtils.formatDurationMs(safeStart)} → ${MediaPlayerUiUtils.formatDurationMs(safeEnd)} (final: $effLabel · ${if (isSweetSpot) "ideal 3–6s ✓" else "máx 10s"})",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSweetSpot) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        RangeSlider(
                            value = safeStart.toFloat()..safeEnd.toFloat(),
                            onValueChange = { range ->
                                val s = range.start.toLong().coerceIn(0L, totalDurationMs)
                                var e = range.endInclusive.toLong().coerceIn(s, totalDurationMs)
                                if (e - s < StickerValidation.MIN_DURATION_MS) {
                                    e = (s + StickerValidation.MIN_DURATION_MS).coerceAtMost(totalDurationMs)
                                }
                                if (e - s > maxSpan) e = s + maxSpan
                                config = config.copy(startMs = s, endMs = e)
                            },
                            valueRange = 0f..totalDurationMs.toFloat()
                        )
                    }

                    Text("Velocidade", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f).forEach { spd ->
                            FilterChip(
                                selected = config.speed == spd,
                                onClick = {
                                    if (totalDurationMs > 0L) {
                                        val maxSpanForSpeed = (StickerValidation.MAX_DURATION_MS * spd).toLong()
                                            .coerceIn(StickerValidation.MIN_DURATION_MS, totalDurationMs)
                                        val clampedEnd = minOf(
                                            config.endMs,
                                            config.startMs + maxSpanForSpeed,
                                            totalDurationMs
                                        ).coerceAtLeast(config.startMs)
                                        config = config.copy(speed = spd, endMs = clampedEnd)
                                    } else {
                                        config = config.copy(speed = spd)
                                    }
                                },
                                label = { Text("${spd}x") },
                                colors = chipColors
                            )
                        }
                    }

                    if (resolvedSourceType == StickerSourceType.GIF) {
                        Text(
                            text = "Recorte e velocidade do GIF são aplicados ao gerar a prévia no WhatsApp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Som da figurinha (WhatsApp)", style = MaterialTheme.typography.labelLarge)

                        if (resolvedSourceType == StickerSourceType.VIDEO) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text("Incluir som do vídeo", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (videoHasAudio) {
                                            "Usa o áudio do trecho selecionado (mesma velocidade)"
                                        } else {
                                            "Este vídeo não tem faixa de áudio"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = config.soundSource == StickerSoundSource.VIDEO,
                                    enabled = videoHasAudio,
                                    onCheckedChange = { enabled ->
                                        editorAudioPreviewPlayer.stop()
                                        if (enabled) {
                                            previewVideoMuted = false
                                            config = config.copy(soundSource = StickerSoundSource.VIDEO)
                                        } else {
                                            previewVideoMuted = true
                                            config = config.copy(soundSource = StickerSoundSource.NONE)
                                        }
                                    }
                                )
                            }

                            if (!config.isAnimated && config.soundSource == StickerSoundSource.VIDEO && videoHasAudio) {
                                val videoAudioKey = "video_${sourceUriString}"
                                val isPlayingVideoClip = editorAudioPreviewPlayer.isPlayingKey(videoAudioKey)
                                OutlinedButton(
                                    onClick = {
                                        editorAudioPreviewPlayer.playTrimmedSegment(
                                            uri = sourceUri,
                                            startMs = config.startMs,
                                            endMs = config.endMs.coerceAtLeast(config.startMs + StickerValidation.MIN_DURATION_MS),
                                            speed = config.speed,
                                            key = videoAudioKey
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        if (isPlayingVideoClip) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isPlayingVideoClip) "Parar trecho de áudio" else "Ouvir trecho do vídeo")
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { audioPickerLauncher.launch(arrayOf("audio/*", "video/*")) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (config.soundSource == StickerSoundSource.EXTERNAL_AUDIO) {
                                        "Trocar áudio externo"
                                    } else {
                                        "Escolher áudio externo"
                                    }
                                )
                            }

                            if (config.soundSource != StickerSoundSource.NONE) {
                                TextButton(
                                    onClick = {
                                        previewVideoMuted = true
                                        editorAudioPreviewPlayer.stop()
                                        config = config.copy(soundSource = StickerSoundSource.NONE)
                                    }
                                ) {
                                    Text("Remover som")
                                }
                            }
                        }

                        if (config.soundSource == StickerSoundSource.EXTERNAL_AUDIO && !config.externalAudioUri.isNullOrBlank()) {
                            val extAudioUri = Uri.parse(config.externalAudioUri)
                            val extAudioKey = "ext_${config.externalAudioUri}"
                            val isPlayingExt = editorAudioPreviewPlayer.isPlayingKey(extAudioKey)

                            Text(
                                text = "Áudio: ${config.externalAudioName ?: "Selecionado"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )

                            if (externalAudioDurationMs > StickerValidation.MIN_DURATION_MS) {
                                val maxExtSpan = StickerValidation.MAX_SOUND_DURATION_MS.coerceAtMost(externalAudioDurationMs)
                                val safeExtStart = config.externalAudioStartMs.coerceIn(0L, externalAudioDurationMs)
                                val safeExtEnd = config.externalAudioEndMs.coerceIn(safeExtStart, externalAudioDurationMs)
                                val extDurSec = String.format(
                                    Locale.US,
                                    "%.1fs",
                                    (safeExtEnd - safeExtStart).coerceAtLeast(StickerValidation.MIN_DURATION_MS) / 1000f
                                )

                                Text(
                                    text = "Trecho do áudio: ${MediaPlayerUiUtils.formatDurationMs(safeExtStart)} → ${MediaPlayerUiUtils.formatDurationMs(safeExtEnd)} ($extDurSec · máx 10s)",
                                    style = MaterialTheme.typography.labelMedium
                                )
                                RangeSlider(
                                    value = safeExtStart.toFloat()..safeExtEnd.toFloat(),
                                    onValueChange = { range ->
                                        val s = range.start.toLong().coerceIn(0L, externalAudioDurationMs)
                                        var e = range.endInclusive.toLong().coerceIn(s, externalAudioDurationMs)
                                        if (e - s < StickerValidation.MIN_DURATION_MS) {
                                            e = (s + StickerValidation.MIN_DURATION_MS).coerceAtMost(externalAudioDurationMs)
                                        }
                                        if (e - s > maxExtSpan) e = s + maxExtSpan
                                        config = config.copy(externalAudioStartMs = s, externalAudioEndMs = e)
                                    },
                                    valueRange = 0f..externalAudioDurationMs.toFloat()
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    editorAudioPreviewPlayer.playTrimmedSegment(
                                        uri = extAudioUri,
                                        startMs = config.externalAudioStartMs,
                                        endMs = config.externalAudioEndMs,
                                        speed = 1f,
                                        key = extAudioKey
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    if (isPlayingExt) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isPlayingExt) "Parar áudio" else "Ouvir trecho do áudio")
                            }
                        }
                    }
                }

                Text("Enquadramento e Forma", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StickerCropMode.entries.forEach { mode ->
                        FilterChip(selected = config.cropMode == mode, onClick = { config = config.copy(cropMode = mode) }, label = { Text(mode.label) }, colors = chipColors)
                    }
                    StickerShape.entries.forEach { shape ->
                        FilterChip(selected = config.shape == shape, onClick = { config = config.copy(shape = shape) }, label = { Text(shape.label) }, colors = chipColors)
                    }
                }

                if (!config.isAnimated) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Remover fundo (IA)", style = MaterialTheme.typography.bodyMedium)
                                    Text("Recorta o sujeito principal usando ML Kit local", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Switch(checked = config.removeBackground, onCheckedChange = { config = config.copy(removeBackground = it) })
                        }
                    }
                }

                OutlinedTextField(
                    value = config.captionText,
                    onValueChange = { config = config.copy(captionText = it.take(60)) },
                    label = { Text("Texto / legenda meme (opcional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (config.captionText.isNotBlank()) {
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(StickerTextPosition.TOP, StickerTextPosition.BOTTOM).forEach { pos ->
                            FilterChip(selected = config.captionPosition == pos, onClick = { config = config.copy(captionPosition = pos) }, label = { Text(pos.label) }, colors = chipColors)
                        }
                        listOf("Branco" to 0xFFFFFFFFL, "Amarelo" to 0xFFFACC15L, "Menta" to 0xFF34D399L).forEach { (lbl, argb) ->
                            FilterChip(selected = config.captionTextColorArgb == argb, onClick = { config = config.copy(captionTextColorArgb = argb) }, label = { Text(lbl) }, colors = chipColors)
                        }
                    }
                }

                Button(
                    onClick = { regeneratePreview(config) },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(busyMessage)
                    } else {
                        Icon(Icons.Default.Preview, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gerar prévia no WhatsApp")
                    }
                }

                if (isBusy) {
                    OutlinedButton(
                        onClick = {
                            conversionJob?.cancel()
                            conversionJob = null
                            isBusy = false
                            Toast.makeText(context, "Conversão cancelada", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Cancelar conversão")
                    }
                }
            }
        }
    }

    if (showNewPackDialog) {
        var packName by remember { mutableStateOf("") }
        var packAuthor by remember { mutableStateOf("Willian") }
        val categoryLabel = StickerPackCategory.of(effectiveIsAnimated, effectiveHasSound).label
        AlertDialog(
            onDismissRequest = { showNewPackDialog = false },
            title = { Text("Novo pacote ($categoryLabel)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = packName, onValueChange = { packName = it }, label = { Text("Nome do pacote") }, singleLine = true)
                    OutlinedTextField(value = packAuthor, onValueChange = { packAuthor = it }, label = { Text("Autor") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        val created = app.stickerPackRepository.createPack(
                            name = packName,
                            publisher = packAuthor,
                            isAnimated = effectiveIsAnimated,
                            hasSound = effectiveHasSound
                        )
                        selectedPackId = created.id
                        showNewPackDialog = false
                    }
                }) { Text("Criar") }
            },
            dismissButton = { TextButton(onClick = { showNewPackDialog = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun LoopingTrimPreviewPlayer(
    uri: Uri,
    startMs: Long,
    endMs: Long,
    speed: Float,
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(uri))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = if (muted) 0f else 1f
            playWhenReady = true
            prepare()
        }
    }
    LaunchedEffect(player, muted) { player.volume = if (muted) 0f else 1f }
    LaunchedEffect(player, speed) { player.setPlaybackSpeed(speed.coerceIn(0.25f, 4f)) }
    LaunchedEffect(player, startMs, endMs) {
        if (player.currentPosition < startMs || player.currentPosition > endMs) player.seekTo(startMs)
        while (true) {
            if (player.currentPosition >= endMs || player.currentPosition < startMs) player.seekTo(startMs)
            delay(120L)
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player
            }
        }
    )
}