package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.MediaMetadata
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs

data class PreviewFormatCandidate(
    val url: String?,
    val ext: String?,
    val vcodec: String?,
    val acodec: String?,
    val height: Int,
    val httpHeaders: Map<String, String> = emptyMap()
)

object LinkPreviewParser {

    private val json = Json { ignoreUnknownKeys = true }
    private val metaTagBlockRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val metaKeyRegex = Regex("""(?:property|name)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val metaContentRegex = Regex("""content\s*=\s*["']([^"']*)["']""", RegexOption.IGNORE_CASE)
    private val titleTagRegex = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val numericDecimalEntityRegex = Regex("""&#(\d+);""")
    private val numericHexEntityRegex = Regex("""&#x([0-9a-fA-F]+);""")

    fun isSafeWebUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun decodeHtmlEntities(input: String): String {
        if (!input.contains('&')) return input
        var decoded = input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'", ignoreCase = true)
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        decoded = numericDecimalEntityRegex.replace(decoded) { match ->
            val code = match.groupValues[1].toIntOrNull()
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        decoded = numericHexEntityRegex.replace(decoded) { match ->
            val code = match.groupValues[1].toIntOrNull(16)
            if (code != null && code in 1..0x10FFFF) String(Character.toChars(code)) else match.value
        }
        return decoded
    }

    fun normalizeUrl(raw: String?): String? {
        val decoded = decodeHtmlEntities(raw.orEmpty()).trim()
        if (decoded.isEmpty()) return null
        val candidate = if (decoded.startsWith("//")) "https:$decoded" else decoded
        return candidate.takeIf(::isSafeWebUrl)
    }

    fun isDirectPlayableVideoUrl(url: String, mimeTypeHint: String? = null): Boolean {
        if (!isSafeWebUrl(url)) return false
        val lower = url.lowercase()
        val path = lower.substringBefore('#').substringBefore('?')
        if (path.endsWith(".m3u8") || path.endsWith(".mpd")) return false

        val mime = mimeTypeHint.orEmpty().trim().lowercase()
        if (mime.startsWith("video/mp4") || mime.startsWith("video/webm")) return true

        if (path.endsWith(".html") || path.endsWith(".htm") || lower.contains("/embed/")) return false

        return path.endsWith(".mp4") ||
            path.endsWith(".m4v") ||
            path.endsWith(".webm") ||
            path.endsWith(".mov") ||
            lower.contains("video.twimg.com") ||
            lower.contains("v.redd.it")
    }

    fun selectPreviewFormat(
        formats: List<PreviewFormatCandidate>,
        fallbackUrl: String?,
        fallbackHeaders: Map<String, String> = emptyMap()
    ): Pair<String, Map<String, String>>? {
        val playable = formats.mapNotNull { candidate ->
            val normalized = normalizeUrl(candidate.url) ?: return@mapNotNull null
            val path = normalized.lowercase().substringBefore('#').substringBefore('?')
            if (path.endsWith(".m3u8") || path.endsWith(".mpd")) return@mapNotNull null
            val extLower = candidate.ext.orEmpty().lowercase()
            if (extLower == "m3u8" || extLower == "mpd") return@mapNotNull null
            val hasVideo = candidate.vcodec.isNullOrBlank() || !candidate.vcodec.equals("none", ignoreCase = true)
            if (!hasVideo) return@mapNotNull null
            val validExt = extLower in setOf("mp4", "webm", "mov", "m4v") || isDirectPlayableVideoUrl(normalized)
            if (!validExt) return@mapNotNull null
            candidate.copy(url = normalized)
        }

        val muxed = playable.filter {
            !it.vcodec.isNullOrBlank() &&
                !it.vcodec.equals("none", ignoreCase = true) &&
                !it.acodec.isNullOrBlank() &&
                !it.acodec.equals("none", ignoreCase = true)
        }

        val comparator = compareBy<PreviewFormatCandidate>(
            { if (it.ext.equals("mp4", ignoreCase = true)) 0 else 1 },
            { if (it.height in 240..720) 0 else 1 },
            { if (it.height > 0) abs(it.height - 480) else 10_000 },
            { if (it.height > 0) it.height else Int.MAX_VALUE }
        )

        val bestMuxed = muxed.minWithOrNull(comparator)
        if (bestMuxed != null) {
            return bestMuxed.url!! to bestMuxed.httpHeaders
        }

        val videoOnlyComparator = compareBy<PreviewFormatCandidate>(
            { if (it.ext.equals("mp4", ignoreCase = true)) 0 else 1 },
            { if (it.height in 1..720) 0 else 1 },
            { if (it.height > 0) abs(it.height - 480) else 10_000 },
            { if (it.height > 0) it.height else Int.MAX_VALUE }
        )
        val bestVideoOnly = playable.minWithOrNull(videoOnlyComparator)
        if (bestVideoOnly != null) {
            return bestVideoOnly.url!! to bestVideoOnly.httpHeaders
        }

        val normalizedFallback = normalizeUrl(fallbackUrl)
        if (normalizedFallback != null) {
            val path = normalizedFallback.lowercase().substringBefore('#').substringBefore('?')
            if (!path.endsWith(".m3u8") && !path.endsWith(".mpd")) {
                return normalizedFallback to fallbackHeaders
            }
        }
        return null
    }

    fun parseOEmbedJson(
        rawJson: String,
        defaultMediaType: MediaItemType = MediaItemType.VIDEO
    ): MediaMetadata? {
        val obj = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject ?: return null
        val title = decodeHtmlEntities(obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()).trim()
        val uploader = decodeHtmlEntities(obj["author_name"]?.jsonPrimitive?.contentOrNull.orEmpty())
            .trim()
            .takeIf { it.isNotBlank() }
        val thumb = normalizeUrl(obj["thumbnail_url"]?.jsonPrimitive?.contentOrNull)
        if (title.isBlank() && thumb == null) return null
        return MediaMetadata(
            title = title.ifBlank { uploader ?: "Mídia" },
            uploader = uploader,
            thumbnailUrl = thumb,
            durationSeconds = null,
            mediaType = defaultMediaType
        )
    }

    fun parseFxTwitterPreview(rawJson: String): MediaMetadata? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonObject ?: return null
        val tweet = root["tweet"]?.jsonObject ?: return null
        val authorObj = tweet["author"]?.jsonObject
        val authorName = authorObj?.get("name")?.jsonPrimitive?.contentOrNull?.trim()
        val screenName = authorObj?.get("screen_name")?.jsonPrimitive?.contentOrNull?.trim()
        val uploader = when {
            !authorName.isNullOrBlank() && !screenName.isNullOrBlank() -> "$authorName (@$screenName)"
            !screenName.isNullOrBlank() -> "@$screenName"
            !authorName.isNullOrBlank() -> authorName
            else -> null
        }

        val rawText = decodeHtmlEntities(tweet["text"]?.jsonPrimitive?.contentOrNull.orEmpty()).trim()
        val title = rawText.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: uploader ?: "Post no X"

        val media = tweet["media"]?.jsonObject
        val videos = media?.get("videos") as? JsonArray
        val photos = media?.get("photos") as? JsonArray
        val itemCount = ((videos?.size ?: 0) + (photos?.size ?: 0)).coerceAtLeast(1)

        val firstVideo = videos?.firstOrNull() as? JsonObject
        if (firstVideo != null) {
            val thumb = normalizeUrl(firstVideo["thumbnail_url"]?.jsonPrimitive?.contentOrNull)
            val stream = normalizeUrl(firstVideo["url"]?.jsonPrimitive?.contentOrNull)
            val durationSec = firstVideo["duration"]?.jsonPrimitive?.doubleOrNull?.toLong()?.takeIf { it > 0L }
            val isGif = firstVideo["type"]?.jsonPrimitive?.contentOrNull.equals("gif", ignoreCase = true)
            return MediaMetadata(
                title = title,
                uploader = uploader,
                thumbnailUrl = thumb,
                durationSeconds = durationSec,
                previewStreamUrl = stream,
                mediaType = if (isGif) MediaItemType.GIF else MediaItemType.VIDEO,
                itemCount = itemCount
            )
        }

        val firstPhoto = photos?.firstOrNull() as? JsonObject
        if (firstPhoto != null) {
            val photoUrl = normalizeUrl(firstPhoto["url"]?.jsonPrimitive?.contentOrNull)
            return MediaMetadata(
                title = title,
                uploader = uploader,
                thumbnailUrl = photoUrl,
                durationSeconds = null,
                mediaType = MediaItemType.IMAGE,
                itemCount = itemCount
            )
        }

        if (rawText.isBlank() && uploader == null) return null
        return MediaMetadata(
            title = title,
            uploader = uploader,
            thumbnailUrl = normalizeUrl(authorObj?.get("avatar_url")?.jsonPrimitive?.contentOrNull),
            durationSeconds = null,
            mediaType = null,
            itemCount = 1
        )
    }

    fun parseRedditPreview(rawJson: String): MediaMetadata? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return null
        val listing = when (root) {
            is JsonArray -> root.firstOrNull() as? JsonObject
            is JsonObject -> root
            else -> null
        } ?: return null

        val postData = listing["data"]?.jsonObject
            ?.get("children")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("data")?.jsonObject
            ?: return null

        val title = decodeHtmlEntities(postData["title"]?.jsonPrimitive?.contentOrNull.orEmpty()).trim()
        val uploader = postData["author"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() && it != "[deleted]" }
            ?.let { "u/$it" }

        val redditVideo = (postData["secure_media"] as? JsonObject)?.get("reddit_video")?.jsonObject
            ?: (postData["media"] as? JsonObject)?.get("reddit_video")?.jsonObject
        val videoFallbackUrl = normalizeUrl(redditVideo?.get("fallback_url")?.jsonPrimitive?.contentOrNull)
        val videoDuration = redditVideo?.get("duration")?.jsonPrimitive?.doubleOrNull?.toLong()?.takeIf { it > 0L }

        var galleryCount = 0
        var firstGalleryUrl: String? = null
        val mediaMetadata = postData["media_metadata"] as? JsonObject
        val galleryItems = (postData["gallery_data"] as? JsonObject)?.get("items") as? JsonArray
        if (mediaMetadata != null && galleryItems != null) {
            galleryItems.forEach { entry ->
                val mediaId = (entry as? JsonObject)?.get("media_id")?.jsonPrimitive?.contentOrNull ?: return@forEach
                val meta = mediaMetadata[mediaId] as? JsonObject ?: return@forEach
                val rawUrl = meta["s"]?.jsonObject?.get("u")?.jsonPrimitive?.contentOrNull
                    ?: meta["s"]?.jsonObject?.get("gif")?.jsonPrimitive?.contentOrNull
                val normalized = normalizeUrl(rawUrl)
                if (normalized != null) {
                    galleryCount++
                    if (firstGalleryUrl == null) firstGalleryUrl = normalized
                }
            }
        }

        val previewImage = normalizeUrl(
            (postData["preview"] as? JsonObject)
                ?.get("images")?.let { it as? JsonArray }
                ?.firstOrNull()?.let { it as? JsonObject }
                ?.get("source")?.let { it as? JsonObject }
                ?.get("url")?.jsonPrimitive?.contentOrNull
        )
        val directDest = normalizeUrl(postData["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull)
        val directDestPath = directDest?.lowercase()?.substringBefore('#')?.substringBefore('?').orEmpty()
        val directDestIsImage = directDestPath.endsWith(".jpg") ||
            directDestPath.endsWith(".jpeg") ||
            directDestPath.endsWith(".png") ||
            directDestPath.endsWith(".webp") ||
            directDestPath.endsWith(".gif")

        val redditThumb = normalizeUrl(postData["thumbnail"]?.jsonPrimitive?.contentOrNull)
        val thumb = firstGalleryUrl
            ?: previewImage
            ?: directDest.takeIf { directDestIsImage }
            ?: redditThumb

        val mediaType = when {
            videoFallbackUrl != null -> MediaItemType.VIDEO
            directDestPath.endsWith(".gif") -> MediaItemType.GIF
            firstGalleryUrl != null || directDestIsImage -> MediaItemType.IMAGE
            else -> null
        }

        if (title.isBlank() && thumb == null && videoFallbackUrl == null) return null
        return MediaMetadata(
            title = title.ifBlank { uploader ?: "Post no Reddit" },
            uploader = uploader,
            thumbnailUrl = thumb,
            durationSeconds = videoDuration,
            previewStreamUrl = videoFallbackUrl,
            mediaType = mediaType,
            itemCount = galleryCount.coerceAtLeast(1)
        )
    }

    fun parseOpenGraphHtml(html: String, pageUrl: String = ""): MediaMetadata? {
        if (html.isBlank()) return null
        val tags = linkedMapOf<String, String>()
        metaTagBlockRegex.findAll(html).forEach { blockMatch ->
            val tag = blockMatch.value
            val key = metaKeyRegex.find(tag)?.groupValues?.get(1)?.trim()?.lowercase() ?: return@forEach
            val rawValue = metaContentRegex.find(tag)?.groupValues?.get(1) ?: return@forEach
            val value = decodeHtmlEntities(rawValue).trim()
            if (value.isNotBlank() && !tags.containsKey(key)) {
                tags[key] = value
            }
        }

        val fallbackTitle = titleTagRegex.find(html)?.groupValues?.get(1)
            ?.let(::decodeHtmlEntities)
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            .orEmpty()

        val title = tags["og:title"]
            ?: tags["twitter:title"]
            ?: fallbackTitle

        val uploader = tags["author"]
            ?: tags["twitter:creator"]
            ?: tags["og:site_name"]

        val thumb = listOf("og:image:secure_url", "og:image", "twitter:image:src", "twitter:image")
            .firstNotNullOfOrNull { key ->
                normalizeUrl(tags[key])?.takeUnless(::isIgnoredAsset)
            }

        val ogVideoType = tags["og:video:type"]
        val videoUrl = listOf("og:video:secure_url", "og:video", "og:video:url", "twitter:player:stream")
            .firstNotNullOfOrNull { key ->
                normalizeUrl(tags[key])?.takeIf { isDirectPlayableVideoUrl(it, ogVideoType) }
            }

        val thumbPath = thumb?.lowercase()?.substringBefore('#')?.substringBefore('?').orEmpty()
        val mediaType = when {
            videoUrl != null -> MediaItemType.VIDEO
            thumbPath.endsWith(".gif") -> MediaItemType.GIF
            thumb != null -> MediaItemType.IMAGE
            else -> null
        }

        if (title.isBlank() && thumb == null && videoUrl == null) return null
        val safeFallbackTitle = pageUrl.substringAfter("://").substringBefore('/').takeIf { it.isNotBlank() } ?: "Mídia"
        return MediaMetadata(
            title = title.ifBlank { uploader ?: safeFallbackTitle },
            uploader = uploader,
            thumbnailUrl = thumb,
            durationSeconds = null,
            previewStreamUrl = videoUrl,
            mediaType = mediaType
        )
    }

    fun inferDirectMediaPreview(url: String): MediaMetadata? {
        val normalized = normalizeUrl(url) ?: return null
        val path = normalized.lowercase().substringBefore('#').substringBefore('?')
        val filename = normalized.substringBefore('#').substringBefore('?').substringAfterLast('/')
            .takeIf { it.isNotBlank() } ?: "Mídia"
        return when {
            path.endsWith(".gif") -> MediaMetadata(
                title = filename,
                uploader = null,
                thumbnailUrl = normalized,
                durationSeconds = null,
                previewStreamUrl = normalized,
                mediaType = MediaItemType.GIF
            )
            path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".png") || path.endsWith(".webp") -> MediaMetadata(
                title = filename,
                uploader = null,
                thumbnailUrl = normalized,
                durationSeconds = null,
                mediaType = MediaItemType.IMAGE
            )
            path.endsWith(".mp4") || path.endsWith(".m4v") || path.endsWith(".webm") || path.endsWith(".mov") -> MediaMetadata(
                title = filename,
                uploader = null,
                thumbnailUrl = null,
                durationSeconds = null,
                previewStreamUrl = normalized,
                mediaType = MediaItemType.VIDEO
            )
            else -> null
        }
    }

    private fun isIgnoredAsset(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("favicon") ||
            lower.contains("apple-touch-icon") ||
            lower.contains("sprite") ||
            lower.contains("1x1")
    }
}
