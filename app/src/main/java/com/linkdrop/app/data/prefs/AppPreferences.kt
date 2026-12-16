package com.linkdrop.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.linkdrop.app.domain.model.AudioFormat
import com.linkdrop.app.domain.model.DownloadOptions
import com.linkdrop.app.domain.model.GifPreset
import com.linkdrop.app.domain.model.MediaMode
import com.linkdrop.app.domain.model.QuickShareAction
import com.linkdrop.app.domain.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "linkdrop_settings")

data class UserSettings(
    val quickShareAction: QuickShareAction = QuickShareAction.ASK_BOTTOM_SHEET,
    val wifiOnlyQueue: Boolean = false,
    val isQueuePaused: Boolean = false,
    val autoOpenClipboardSheet: Boolean = false,
    val useDynamicColor: Boolean = false,
    val defaultMode: MediaMode = MediaMode.AUTO,
    val defaultVideoQuality: VideoQuality = VideoQuality.P1080,
    val defaultAudioFormat: AudioFormat = AudioFormat.M4A,
    val defaultGifPreset: GifPreset = GifPreset.BALANCED_480P_15FPS,
    val rootFolderName: String = "LinkDrop",
    val maxConcurrentDownloads: Int = 3,
    val autoUpdateYtDlp: Boolean = true,
    val githubReleasesRepo: String = "WillianFaino/linkdrop"
) {
    val instantDownloadEnabled: Boolean
        get() = quickShareAction == QuickShareAction.DOWNLOAD_NOW

    fun toDefaultOptions(): DownloadOptions = DownloadOptions(
        mode = defaultMode,
        videoQuality = defaultVideoQuality,
        audioFormat = defaultAudioFormat,
        gifPreset = defaultGifPreset,
        allowPlaylist = false
    )
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val INSTANT_DOWNLOAD = booleanPreferencesKey("instant_download")
        val QUICK_SHARE_ACTION = stringPreferencesKey("quick_share_action")
        val WIFI_ONLY_QUEUE = booleanPreferencesKey("wifi_only_queue")
        val QUEUE_PAUSED = booleanPreferencesKey("queue_paused")
        val AUTO_OPEN_CLIPBOARD_SHEET = booleanPreferencesKey("auto_open_clipboard_sheet")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val DEFAULT_VIDEO_QUALITY = stringPreferencesKey("default_video_quality")
        val DEFAULT_AUDIO_FORMAT = stringPreferencesKey("default_audio_format")
        val DEFAULT_GIF_PRESET = stringPreferencesKey("default_gif_preset")
        val ROOT_FOLDER_NAME = stringPreferencesKey("root_folder_name")
        val MAX_CONCURRENT = intPreferencesKey("max_concurrent")
        val AUTO_UPDATE_YTDLP = booleanPreferencesKey("auto_update_ytdlp")
        val GITHUB_REPO = stringPreferencesKey("github_releases_repo")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        val action = prefs[Keys.QUICK_SHARE_ACTION]
            ?.let { runCatching { QuickShareAction.valueOf(it) }.getOrNull() }
            ?: if (prefs[Keys.INSTANT_DOWNLOAD] == true) QuickShareAction.DOWNLOAD_NOW else QuickShareAction.ASK_BOTTOM_SHEET

        UserSettings(
            quickShareAction = action,
            wifiOnlyQueue = prefs[Keys.WIFI_ONLY_QUEUE] ?: false,
            isQueuePaused = prefs[Keys.QUEUE_PAUSED] ?: false,
            autoOpenClipboardSheet = prefs[Keys.AUTO_OPEN_CLIPBOARD_SHEET] ?: false,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            defaultMode = prefs[Keys.DEFAULT_MODE]?.let { runCatching { MediaMode.valueOf(it) }.getOrNull() } ?: MediaMode.AUTO,
            defaultVideoQuality = prefs[Keys.DEFAULT_VIDEO_QUALITY]?.let { runCatching { VideoQuality.valueOf(it) }.getOrNull() } ?: VideoQuality.P1080,
            defaultAudioFormat = prefs[Keys.DEFAULT_AUDIO_FORMAT]?.let { runCatching { AudioFormat.valueOf(it) }.getOrNull() } ?: AudioFormat.M4A,
            defaultGifPreset = prefs[Keys.DEFAULT_GIF_PRESET]?.let { runCatching { GifPreset.valueOf(it) }.getOrNull() } ?: GifPreset.BALANCED_480P_15FPS,
            rootFolderName = prefs[Keys.ROOT_FOLDER_NAME]?.takeIf { it.isNotBlank() } ?: "LinkDrop",
            maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT] ?: 3).coerceIn(1, 5),
            autoUpdateYtDlp = prefs[Keys.AUTO_UPDATE_YTDLP] ?: true,
            githubReleasesRepo = prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: "WillianFaino/linkdrop"
        )
    }

    suspend fun currentSettings(): UserSettings = settingsFlow.first()

    suspend fun setQuickShareAction(action: QuickShareAction) {
        context.dataStore.edit {
            it[Keys.QUICK_SHARE_ACTION] = action.name
            it[Keys.INSTANT_DOWNLOAD] = (action == QuickShareAction.DOWNLOAD_NOW)
        }
    }

    suspend fun setWifiOnlyQueue(enabled: Boolean) {
        context.dataStore.edit { it[Keys.WIFI_ONLY_QUEUE] = enabled }
    }

    suspend fun setQueuePaused(paused: Boolean) {
        context.dataStore.edit { it[Keys.QUEUE_PAUSED] = paused }
    }

    suspend fun setAutoOpenClipboardSheet(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_OPEN_CLIPBOARD_SHEET] = enabled }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setDefaultMode(mode: MediaMode) {
        context.dataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setDefaultVideoQuality(quality: VideoQuality) {
        context.dataStore.edit { it[Keys.DEFAULT_VIDEO_QUALITY] = quality.name }
    }

    suspend fun setDefaultAudioFormat(format: AudioFormat) {
        context.dataStore.edit { it[Keys.DEFAULT_AUDIO_FORMAT] = format.name }
    }

    suspend fun setDefaultGifPreset(preset: GifPreset) {
        context.dataStore.edit { it[Keys.DEFAULT_GIF_PRESET] = preset.name }
    }

    suspend fun setRootFolderName(name: String) {
        val sanitized = name.trim().replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "LinkDrop" }
        context.dataStore.edit { it[Keys.ROOT_FOLDER_NAME] = sanitized }
    }

    suspend fun setMaxConcurrentDownloads(count: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENT] = count.coerceIn(1, 5) }
    }

    suspend fun setAutoUpdateYtDlp(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_UPDATE_YTDLP] = enabled }
    }
}