package com.linkdrop.app.domain.model

import kotlinx.serialization.Serializable

enum class MediaMode(val label: String) {
    AUTO("Auto"),
    VIDEO("Vídeo"),
    AUDIO("Áudio"),
    GIF("GIF"),
    IMAGE_CAROUSEL("Imagens")
}

enum class VideoQuality(val label: String, val maxHeight: Int?) {
    BEST("Máxima", null),
    P1080("1080p", 1080),
    P720("720p", 720),
    P480("480p", 480),
    P360("360p", 360)
}

enum class AudioFormat(val label: String, val extension: String) {
    M4A("M4A (AAC)", "m4a"),
    MP3("MP3", "mp3")
}

enum class GifPreset(
    val label: String,
    val width: Int,
    val fps: Int,
    val maxColors: Int
) {
    COMPACT_360P_12FPS("Compacto (360p · 12fps)", 360, 12, 96),
    BALANCED_480P_15FPS("Equilibrado (480p · 15fps)", 480, 15, 128),
    HIGH_720P_20FPS("Alta (720p · 20fps)", 720, 20, 256)
}

enum class SocialPlatform(
    val displayName: String,
    val loginUrl: String,
    val domains: List<String>
) {
    INSTAGRAM(
        displayName = "Instagram",
        loginUrl = "https://www.instagram.com/accounts/login/",
        domains = listOf("instagram.com", "instagr.am")
    ),
    TIKTOK(
        displayName = "TikTok",
        loginUrl = "https://www.tiktok.com/login",
        domains = listOf("tiktok.com", "vm.tiktok.com", "vt.tiktok.com")
    ),
    TWITTER_X(
        displayName = "X (Twitter)",
        loginUrl = "https://x.com/i/flow/login",
        domains = listOf("x.com", "twitter.com", "mobile.twitter.com", "t.co", "fxtwitter.com", "vxtwitter.com")
    ),
    YOUTUBE(
        displayName = "YouTube",
        loginUrl = "https://accounts.google.com/ServiceLogin?service=youtube",
        domains = listOf("youtube.com", "youtu.be", "music.youtube.com", "m.youtube.com")
    ),
    REDDIT(
        displayName = "Reddit",
        loginUrl = "https://www.reddit.com/login/",
        domains = listOf("reddit.com", "old.reddit.com", "redd.it", "v.redd.it", "i.redd.it")
    ),
    FACEBOOK(
        displayName = "Facebook",
        loginUrl = "https://m.facebook.com/login/",
        domains = listOf("facebook.com", "m.facebook.com", "fb.watch", "fb.com")
    ),
    THREADS(
        displayName = "Threads",
        loginUrl = "https://www.threads.net/login",
        domains = listOf("threads.net", "threads.com")
    ),
    GENERIC(
        displayName = "Link Web",
        loginUrl = "",
        domains = emptyList()
    )
}

enum class DownloadStatus(val label: String) {
    QUEUED("Na fila"),
    EXTRACTING("Analisando"),
    DOWNLOADING("Baixando"),
    CONVERTING("Convertendo"),
    COMPLETED("Concluído"),
    PAUSED("Pausado"),
    FAILED("Falhou"),
    CANCELLED("Cancelado");

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    val isActive: Boolean
        get() = this == QUEUED || this == EXTRACTING || this == DOWNLOADING || this == CONVERTING
}

enum class MediaItemType(val folderName: String) {
    VIDEO("Vídeos"),
    AUDIO("Áudios"),
    GIF("GIFs"),
    IMAGE("Imagens")
}

@Serializable
data class DownloadOptions(
    val mode: MediaMode = MediaMode.AUTO,
    val videoQuality: VideoQuality = VideoQuality.P1080,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val gifPreset: GifPreset = GifPreset.BALANCED_480P_15FPS,
    val allowPlaylist: Boolean = false
)

data class ExtractedMediaItem(
    val url: String,
    val type: MediaItemType,
    val suggestedFilename: String? = null
)

data class MediaMetadata(
    val title: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long?
)
