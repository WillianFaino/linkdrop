package com.linkdrop.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.linkdrop.app.data.cookies.CookieStore
import com.linkdrop.app.data.db.LinkDropDatabase
import com.linkdrop.app.data.prefs.AppPreferences
import com.linkdrop.app.data.storage.MediaStoreSaver
import com.linkdrop.app.data.update.ApkUpdater
import com.linkdrop.app.data.update.GithubReleaseChecker
import com.linkdrop.app.data.worker.DownloadQueueManager
import com.linkdrop.app.engine.HybridDownloadEngine
import com.linkdrop.app.engine.LinkPreviewFetcher
import com.linkdrop.app.engine.NativeImageExtractor
import com.linkdrop.app.engine.YtDlpEngine
import com.linkdrop.app.stickers.BackgroundRemover
import com.linkdrop.app.stickers.StickerConverter
import com.linkdrop.app.stickers.StickerPackRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class LinkDropApplication : Application(), ImageLoaderFactory {

    lateinit var database: LinkDropDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var cookieStore: CookieStore
        private set
    lateinit var mediaStoreSaver: MediaStoreSaver
        private set
    lateinit var ytDlpEngine: YtDlpEngine
        private set
    lateinit var nativeImageExtractor: NativeImageExtractor
        private set
    lateinit var hybridEngine: HybridDownloadEngine
        private set
    lateinit var linkPreviewFetcher: LinkPreviewFetcher
        private set
    lateinit var queueManager: DownloadQueueManager
        private set
    lateinit var releaseChecker: GithubReleaseChecker
        private set
    lateinit var apkUpdater: ApkUpdater
        private set
    lateinit var stickerPackRepository: StickerPackRepository
        private set
    lateinit var stickerConverter: StickerConverter
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        database = LinkDropDatabase.getInstance(this)
        preferences = AppPreferences(this)
        cookieStore = CookieStore(this)
        mediaStoreSaver = MediaStoreSaver(this)
        ytDlpEngine = YtDlpEngine(this)
        nativeImageExtractor = NativeImageExtractor { url -> cookieStore.cookieHeaderForUrl(url) }
        hybridEngine = HybridDownloadEngine(ytDlpEngine, nativeImageExtractor)
        linkPreviewFetcher = LinkPreviewFetcher(
            cookieHeaderProvider = { url -> cookieStore.cookieHeaderForUrl(url) },
            ytDlpEngine = ytDlpEngine,
            cookieFileProvider = { cookieStore.cookieFile }
        )
        queueManager = DownloadQueueManager(this, database.downloadDao(), preferences, hybridEngine, linkPreviewFetcher)
        releaseChecker = GithubReleaseChecker()
        apkUpdater = ApkUpdater(this)
        stickerPackRepository = StickerPackRepository(this, database.stickerDao(), mediaStoreSaver)
        stickerConverter = StickerConverter(this, ytDlpEngine, BackgroundRemover())

        appScope.launch {
            runCatching { apkUpdater.cleanupOldApks() }
            runCatching {
                ytDlpEngine.ensureInitialized()
                if (preferences.currentSettings().autoUpdateYtDlp) {
                    ytDlpEngine.updateExtractor()
                }
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .crossfade(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                getString(R.string.notification_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_downloads_desc)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "linkdrop_downloads"
    }
}