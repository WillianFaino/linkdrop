package com.linkdrop.app.engine

import android.net.Uri
import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.MediaMetadata
import com.linkdrop.app.domain.model.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class LinkPreviewFetcher(
    private val cookieHeaderProvider: (String) -> String?,
    private val ytDlpEngine: YtDlpEngine,
    private val cookieFileProvider: () -> File?
) {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    private val cache = ConcurrentHashMap<String, MediaMetadata>()

    fun getCached(url: String): MediaMetadata? = cache[url]

    suspend fun fetchFastPreview(url: String): MediaMetadata? = withContext(Dispatchers.IO) {
        if (!LinkPreviewParser.isSafeWebUrl(url)) return@withContext null
        cache[url]?.let { return@withContext it }

        LinkPreviewParser.inferDirectMediaPreview(url)?.let { direct ->
            putCache(url, direct)
            return@withContext direct
        }

        val platform = UrlParser.detectPlatform(url)
        val fastMeta = when (platform) {
            SocialPlatform.YOUTUBE -> fetchYouTubeOEmbed(url) ?: fetchOpenGraph(url)
            SocialPlatform.TWITTER_X -> fetchTwitterPreview(url) ?: fetchOpenGraph(url)
            SocialPlatform.REDDIT -> fetchRedditPreview(url) ?: fetchOpenGraph(url)
            SocialPlatform.TIKTOK -> fetchTikTokOEmbed(url) ?: fetchOpenGraph(url)
            else -> fetchOpenGraph(url)
        }

        val resolved = fastMeta ?: withTimeoutOrNull(8_000L) {
            ytDlpEngine.fetchMetadata(url, cookieFileProvider())
        }
        if (resolved != null) {
            putCache(url, resolved)
        }
        resolved
    }

    suspend fun resolvePlayablePreview(url: String): MediaMetadata? = withContext(Dispatchers.IO) {
        if (!LinkPreviewParser.isSafeWebUrl(url)) return@withContext null
        val existing = cache[url]
        if (existing?.previewStreamUrl != null) {
            return@withContext existing
        }

        val extracted = withTimeoutOrNull(15_000L) {
            ytDlpEngine.fetchMetadata(url, cookieFileProvider())
        }

        val merged = when {
            existing != null && extracted != null -> existing.copy(
                title = existing.title.ifBlank { extracted.title },
                uploader = existing.uploader ?: extracted.uploader,
                thumbnailUrl = existing.thumbnailUrl ?: extracted.thumbnailUrl,
                durationSeconds = existing.durationSeconds ?: extracted.durationSeconds,
                previewStreamUrl = extracted.previewStreamUrl ?: existing.previewStreamUrl,
                previewHttpHeaders = if (extracted.previewHttpHeaders.isNotEmpty()) {
                    extracted.previewHttpHeaders
                } else {
                    existing.previewHttpHeaders
                },
                mediaType = extracted.mediaType ?: existing.mediaType
            )
            extracted != null -> extracted
            else -> existing
        }
        if (merged != null) {
            putCache(url, merged)
        }
        merged
    }

    suspend fun fetchBatchPreviews(
        urls: List<String>,
        maxConcurrency: Int = 3,
        onResolved: (url: String, metadata: MediaMetadata?) -> Unit
    ) = coroutineScope {
        val semaphore = Semaphore(maxConcurrency.coerceAtLeast(1))
        urls.distinct().map { url ->
            async {
                val meta = semaphore.withPermit {
                    runCatching { fetchFastPreview(url) }.getOrNull()
                }
                onResolved(url, meta)
            }
        }.awaitAll()
    }

    private fun fetchYouTubeOEmbed(url: String): MediaMetadata? {
        val encoded = Uri.encode(url)
        val oembedUrl = "https://www.youtube.com/oembed?url=$encoded&format=json"
        val body = fetchText(oembedUrl, cookieUrl = null) ?: return null
        return LinkPreviewParser.parseOEmbedJson(body, MediaItemType.VIDEO)
    }

    private fun fetchTikTokOEmbed(url: String): MediaMetadata? {
        val encoded = Uri.encode(url)
        val oembedUrl = "https://www.tiktok.com/oembed?url=$encoded"
        val body = fetchText(oembedUrl, cookieUrl = null) ?: return null
        return LinkPreviewParser.parseOEmbedJson(body, MediaItemType.VIDEO)
    }

    private fun fetchTwitterPreview(url: String): MediaMetadata? {
        val resolvedUrl = if (url.contains("t.co/", ignoreCase = true)) followRedirect(url) else url
        val match = Regex("""(?:x|twitter)\.com/([^/]+)/status/(\d+)""", RegexOption.IGNORE_CASE)
            .find(resolvedUrl) ?: return null
        val user = match.groupValues[1]
        val id = match.groupValues[2]
        val body = fetchText("https://api.fxtwitter.com/$user/status/$id", cookieUrl = null) ?: return null
        return LinkPreviewParser.parseFxTwitterPreview(body)
    }

    private fun fetchRedditPreview(url: String): MediaMetadata? {
        val resolvedUrl = followRedirect(url)
        val clean = resolvedUrl.substringBefore('?').trimEnd('/')
        val jsonUrl = if (clean.endsWith(".json")) clean else "$clean.json"
        val body = fetchText(jsonUrl, cookieUrl = resolvedUrl) ?: return null
        return LinkPreviewParser.parseRedditPreview(body)
    }

    private fun fetchOpenGraph(url: String): MediaMetadata? {
        val html = fetchText(url, cookieUrl = url) ?: return null
        return LinkPreviewParser.parseOpenGraphHtml(html, url)
    }

    private fun followRedirect(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .build()
        return runCatching {
            client.newCall(req).execute().use { resp ->
                resp.request.url.toString()
            }
        }.getOrDefault(url)
    }

    private fun fetchText(url: String, cookieUrl: String?): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "text/html,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "pt-BR,pt;q=0.9,en-US;q=0.8")

        cookieUrl?.let { target ->
            cookieHeaderProvider(target)?.takeIf { it.isNotBlank() }?.let { cookieHeader ->
                builder.header("Cookie", cookieHeader)
            }
        }

        return runCatching {
            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                resp.body?.string()?.take(MAX_BODY_CHARS)
            }
        }.getOrNull()
    }

    private fun putCache(url: String, metadata: MediaMetadata) {
        if (cache.size > MAX_CACHE_ENTRIES) {
            cache.clear()
        }
        cache[url] = metadata
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 80
        private const val MAX_BODY_CHARS = 512 * 1024
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
