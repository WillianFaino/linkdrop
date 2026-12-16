package com.linkdrop.app.ui.components

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.AudioFormat
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.GifPreset
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.MediaMetadata
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.VideoQuality
import com.linkdrop.app.engine.LinkPreviewFetcher
import com.linkdrop.app.ui.theme.platformBrandColor
import kotlinx.coroutines.launch

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickDownloadSheet(
    urls: List<String>,
    initialOptions: DownloadOptions,
    previewFetcher: LinkPreviewFetcher,
    onDismiss: () -> Unit,
    onConfirm: (DownloadOptions, Map<String, MediaMetadata>) -> Unit,
    onQueueOnly: (DownloadOptions, Map<String, MediaMetadata>) -> Unit = onConfirm
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var options by remember(initialOptions) { mutableStateOf(initialOptions) }

    val distinctUrls = remember(urls) { urls.distinct() }
    var activeIndex by remember(distinctUrls) { mutableIntStateOf(0) }
    val activeUrl = distinctUrls.getOrNull(activeIndex).orEmpty()
    val activePlatform = remember(activeUrl) { UrlParser.detectPlatform(activeUrl) }

    val previews = remember(distinctUrls) { mutableStateMapOf<String, MediaMetadata>() }
    val loadingUrls = remember(distinctUrls) { mutableStateMapOf<String, Boolean>() }

    var isPlayingPreview by remember(activeUrl) { mutableStateOf(false) }
    var isResolvingStream by remember(activeUrl) { mutableStateOf(false) }
    var isMuted by remember { mutableStateOf(false) }
    var streamError by remember(activeUrl) { mutableStateOf<String?>(null) }

    LaunchedEffect(distinctUrls) {
        if (distinctUrls.isEmpty()) return@LaunchedEffect
        val pending = mutableListOf<String>()
        distinctUrls.forEach { url ->
            val cached = previewFetcher.getCached(url)
            if (cached != null) {
                previews[url] = cached
                loadingUrls[url] = false
            } else {
                loadingUrls[url] = true
                pending += url
            }
        }
        if (pending.isNotEmpty()) {
            previewFetcher.fetchBatchPreviews(pending) { url, meta ->
                loadingUrls[url] = false
                if (meta != null) {
                    previews[url] = meta
                }
            }
        }
    }

    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
    )

    ModalBottomSheet(
        onDismissRequest = {
            isPlayingPreview = false
            onDismiss()
        },
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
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
                    text = if (distinctUrls.size > 1) "Baixar ${distinctUrls.size} links" else "Baixar mídia",
                    style = MaterialTheme.typography.titleLarge
                )
                AssistChip(
                    onClick = {},
                    label = { Text(activePlatform.displayName) }
                )
            }

            if (distinctUrls.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    distinctUrls.forEachIndexed { idx, url ->
                        val itemPreview = previews[url]
                        val isLoadingItem = loadingUrls[url] == true && itemPreview == null
                        val selected = idx == activeIndex
                        val itemPlatform = remember(url) { UrlParser.detectPlatform(url) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .width(78.dp)
                                .clickable {
                                    activeIndex = idx
                                    isPlayingPreview = false
                                    streamError = null
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        itemPreview?.thumbnailUrl != null -> {
                                            AsyncImage(
                                                model = itemPreview.thumbnailUrl,
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                        isLoadingItem -> {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp
                                            )
                                        }
                                        else -> {
                                            Icon(
                                                imageVector = Icons.Default.PlayCircle,
                                                contentDescription = null,
                                                tint = platformBrandColor(itemPlatform),
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = "#${idx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            if (activeUrl.isNotBlank()) {
                val activePreview = previews[activeUrl]
                val isLoadingActive = loadingUrls[activeUrl] == true && activePreview == null

                if (isPlayingPreview && activePreview?.previewStreamUrl != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            BottomSheetVideoPreviewPlayer(
                                streamUrl = activePreview.previewStreamUrl,
                                httpHeaders = activePreview.previewHttpHeaders,
                                isMuted = isMuted,
                                onError = {
                                    streamError = "Não foi possível reproduzir esta prévia — o download funciona normalmente."
                                    isPlayingPreview = false
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.6f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    IconButton(
                                        onClick = { isMuted = !isMuted },
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = if (isMuted) {
                                                Icons.AutoMirrored.Filled.VolumeOff
                                            } else {
                                                Icons.AutoMirrored.Filled.VolumeUp
                                            },
                                            contentDescription = if (isMuted) "Ativar som" else "Silenciar",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Black.copy(alpha = 0.6f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    IconButton(
                                        onClick = { isPlayingPreview = false },
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Fechar prévia",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    activePreview.title.takeIf { it.isNotBlank() }?.let { title ->
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isLoadingActive) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Carregando prévia...",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = activeUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            val canTryVideoPlay = activePreview?.mediaType != MediaItemType.IMAGE &&
                                activePreview?.mediaType != MediaItemType.GIF
                            val triggerVideoPreview = {
                                if (activePreview?.previewStreamUrl != null) {
                                    streamError = null
                                    isPlayingPreview = true
                                } else if (!isResolvingStream) {
                                    scope.launch {
                                        isResolvingStream = true
                                        streamError = null
                                        val resolved = previewFetcher.resolvePlayablePreview(activeUrl)
                                        if (resolved != null) {
                                            previews[activeUrl] = resolved
                                        }
                                        isResolvingStream = false
                                        if (resolved?.previewStreamUrl != null) {
                                            isPlayingPreview = true
                                        } else {
                                            streamError = "Prévia em vídeo indisponível — o download funciona normalmente."
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(88.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                        .then(
                                            if (canTryVideoPlay) {
                                                Modifier.clickable { triggerVideoPreview() }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val thumbModel = when {
                                        !activePreview?.thumbnailUrl.isNullOrBlank() -> activePreview?.thumbnailUrl
                                        activePreview?.mediaType == MediaItemType.GIF && !activePreview.previewStreamUrl.isNullOrBlank() ->
                                            activePreview.previewStreamUrl
                                        else -> null
                                    }
                                    if (thumbModel != null) {
                                        AsyncImage(
                                            model = thumbModel,
                                            contentDescription = activePreview?.title ?: "Prévia",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = if (activePreview?.mediaType == MediaItemType.IMAGE) {
                                                Icons.Default.Image
                                            } else {
                                                Icons.Default.PlayCircle
                                            },
                                            contentDescription = null,
                                            tint = platformBrandColor(activePlatform),
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }

                                    if (canTryVideoPlay) {
                                        Surface(
                                            shape = CircleShape,
                                            color = Color.Black.copy(alpha = 0.6f),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                if (isResolvingStream) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(18.dp),
                                                        color = Color.White,
                                                        strokeWidth = 2.dp
                                                    )
                                                } else {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Reproduzir prévia",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(22.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    val itemCount = activePreview?.itemCount ?: 1
                                    if (itemCount > 1) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.Black.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = "$itemCount itens",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }

                                    val durationSec = activePreview?.durationSeconds
                                    if (durationSec != null && durationSec > 0L) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color.Black.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(4.dp)
                                        ) {
                                            Text(
                                                text = MediaPlayerUiUtils.formatDurationMs(durationSec * 1000L),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = activePreview?.title?.takeIf { it.isNotBlank() }
                                            ?: activePlatform.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    activePreview?.uploader?.takeIf { it.isNotBlank() }?.let { uploader ->
                                        Text(
                                            text = uploader,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = activeUrl,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (streamError != null) {
                                        Text(
                                            text = streamError!!,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else if (canTryVideoPlay) {
                                        Text(
                                            text = if (isResolvingStream) {
                                                "Carregando vídeo de prévia..."
                                            } else {
                                                "Toque no play para assistir a prévia"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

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
                    onClick = {
                        isPlayingPreview = false
                        onQueueOnly(options, previews.toMap())
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Na fila")
                }

                Button(
                    onClick = {
                        isPlayingPreview = false
                        onConfirm(options, previews.toMap())
                    },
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

@OptIn(UnstableApi::class)
@Composable
private fun BottomSheetVideoPreviewPlayer(
    streamUrl: String,
    httpHeaders: Map<String, String>,
    isMuted: Boolean,
    onError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val exoPlayer = remember(streamUrl, httpHeaders) {
        val dataSourceFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .apply {
                if (httpHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(httpHeaders)
                }
            }
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(streamUrl))
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
                prepare()
            }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                onError()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        exoPlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = true
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                player = exoPlayer
            }
        },
        update = { view ->
            if (view.player !== exoPlayer) {
                view.player = exoPlayer
            }
        }
    )
}