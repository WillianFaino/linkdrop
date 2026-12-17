package com.linkdrop.app.ui.components

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import java.io.File

@Stable
class StickerSoundPlayerHandle internal constructor(
    internal val player: ExoPlayer
) {
    var isPlaying by mutableStateOf(false)
        internal set

    var activeKey by mutableStateOf<String?>(null)
        internal set

    internal var trimEndMs by mutableStateOf<Long?>(null)

    fun isPlayingKey(key: String): Boolean = isPlaying && activeKey == key

    fun playOrToggle(file: File) {
        val key = file.absolutePath
        if (isPlaying && activeKey == key) {
            stop()
            return
        }
        if (!file.exists() || file.length() == 0L) return
        trimEndMs = null
        activeKey = key
        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.setPlaybackSpeed(1f)
        player.volume = 1f
        player.prepare()
        player.play()
    }

    fun playTrimmedSegment(
        uri: Uri,
        startMs: Long,
        endMs: Long,
        speed: Float = 1f,
        key: String = uri.toString()
    ) {
        if (isPlaying && activeKey == key) {
            stop()
            return
        }
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 250L)
        trimEndMs = safeEnd
        activeKey = key
        player.setMediaItem(MediaItem.fromUri(uri))
        player.repeatMode = Player.REPEAT_MODE_OFF
        player.setPlaybackSpeed(speed.coerceIn(0.25f, 4f))
        player.volume = 1f
        player.prepare()
        player.seekTo(safeStart)
        player.play()
    }

    fun stop() {
        trimEndMs = null
        activeKey = null
        isPlaying = false
        player.stop()
        player.clearMediaItems()
    }
}

@Composable
fun rememberStickerSoundPlayer(): StickerSoundPlayerHandle {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_OFF
            volume = 1f
        }
    }
    val handle = remember(player) { StickerSoundPlayerHandle(player) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                handle.isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    handle.stop()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                handle.stop()
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(handle.isPlaying, handle.trimEndMs, handle.activeKey) {
        val endLimit = handle.trimEndMs
        if (handle.isPlaying && endLimit != null) {
            while (handle.isPlaying && handle.trimEndMs == endLimit) {
                if (player.currentPosition >= endLimit) {
                    handle.stop()
                    break
                }
                delay(80L)
            }
        }
    }

    return handle
}
