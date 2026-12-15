package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.ExtractedMediaItem
import com.linkdrop.app.domain.model.MediaItemType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object NativeImageExtractorParser {

    private val json = Json { ignoreUnknownKeys = true }

    private val metaTagRegex = Regex(
        """<meta[^>]+(?:property|name)=["'](og:image|og:image:secure_url|twitter:image|twitter:image:src|og:video|og:video:secure_url)["'][^>]+content=["']([^"']+)["']""",
        RegexOption.IGNORE_CASE
    )
    private val metaTagReverseRegex = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["'](og:image|og:image:secure_url|twitter:image|twitter:image:src|og:video|og:video:secure_url)["']""",
        RegexOption.IGNORE_CASE
    )
    private val instagramDisplayUrlRegex = Regex(
        """"display_url"\s*:\s*"(https?:\\?/\\?/[^"]+)""""
    )

    fun parseRedditJson(rawJson: String): List<ExtractedMediaItem> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() ?: return emptyList()
        val listing = (root as? JsonArray)?.firstOrNull()?.jsonObject ?: return emptyList()
        val postData = listing["data"]?.jsonObject
            ?.get("children")?.jsonArray
            ?.firstOrNull()?.jsonObject
            ?.get("data")?.jsonObject
            ?: return emptyList()

        val items = mutableListOf<ExtractedMediaItem>()

        val mediaMetadata = postData["media_metadata"] as? JsonObject
        val galleryItems = (postData["gallery_data"] as? JsonObject)?.get("items") as? JsonArray
        if (mediaMetadata != null && galleryItems != null) {
            galleryItems.forEachIndexed { index, entry ->
                val mediaId = entry.jsonObject["media_id"]?.jsonPrimitive?.contentOrNull ?: return@forEachIndexed
                val meta = mediaMetadata[mediaId]?.jsonObject ?: return@forEachIndexed
                val mime = meta["m"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val rawUrl = meta["s"]?.jsonObject?.get("u")?.jsonPrimitive?.contentOrNull
                    ?: meta["s"]?.jsonObject?.get("gif")?.jsonPrimitive?.contentOrNull
                val cleanUrl = rawUrl?.replace("&amp;", "&")
                if (!cleanUrl.isNullOrBlank()) {
                    val isGif = mime.contains("gif", ignoreCase = true) || cleanUrl.contains(".gif", ignoreCase = true)
                    items += ExtractedMediaItem(
                        url = cleanUrl,
                        type = if (isGif) MediaItemType.GIF else MediaItemType.IMAGE,
                        suggestedFilename = "reddit_${index + 1}.${if (isGif) "gif" else "jpg"}"
                    )
                }
            }
        }

        if (items.isNotEmpty()) return items.distinctBy { it.url }

        val directUrl = postData["url_overridden_by_dest"]?.jsonPrimitive?.contentOrNull
            ?.replace("&amp;", "&")
        if (!directUrl.isNullOrBlank() && isDirectMediaUrl(directUrl)) {
            val isGif = directUrl.lowercase().contains(".gif")
            items += ExtractedMediaItem(
                url = directUrl,
                type = if (isGif) MediaItemType.GIF else MediaItemType.IMAGE
            )
        }

        return items
    }

    fun parseFxTwitterJson(rawJson: String): List<ExtractedMediaItem> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull()?.jsonObject ?: return emptyList()
        val tweet = root["tweet"]?.jsonObject ?: return emptyList()
        val media = tweet["media"]?.jsonObject ?: return emptyList()

        val items = mutableListOf<ExtractedMediaItem>()

        (media["photos"] as? JsonArray)?.forEachIndexed { index, photoEl ->
            val url = photoEl.jsonObject["url"]?.jsonPrimitive?.contentOrNull
            if (!url.isNullOrBlank()) {
                items += ExtractedMediaItem(
                    url = url,
                    type = MediaItemType.IMAGE,
                    suggestedFilename = "x_photo_${index + 1}.jpg"
                )
            }
        }

        (media["videos"] as? JsonArray)?.forEachIndexed { index, videoEl ->
            val url = videoEl.jsonObject["url"]?.jsonPrimitive?.contentOrNull
            val typeStr = videoEl.jsonObject["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (!url.isNullOrBlank()) {
                val isGif = typeStr.equals("gif", ignoreCase = true)
                items += ExtractedMediaItem(
                    url = url,
                    type = if (isGif) MediaItemType.GIF else MediaItemType.VIDEO,
                    suggestedFilename = "x_video_${index + 1}.mp4"
                )
            }
        }

        return items.distinctBy { it.url }
    }

    fun parseHtmlMedia(html: String): List<ExtractedMediaItem> {
        val items = mutableListOf<ExtractedMediaItem>()

        instagramDisplayUrlRegex.findAll(html).forEach { match ->
            val unescaped = unescapeJsonUrl(match.groupValues[1])
            if (!isIgnoredAsset(unescaped)) {
                items += ExtractedMediaItem(url = unescaped, type = MediaItemType.IMAGE)
            }
        }

        if (items.isNotEmpty()) {
            return items.distinctBy { it.url }
        }

        val candidates = mutableListOf<Pair<String, String>>()
        metaTagRegex.findAll(html).forEach {
            candidates += it.groupValues[1].lowercase() to it.groupValues[2].replace("&amp;", "&")
        }
        metaTagReverseRegex.findAll(html).forEach {
            candidates += it.groupValues[2].lowercase() to it.groupValues[1].replace("&amp;", "&")
        }

        candidates.forEach { (tag, url) ->
            if (!url.startsWith("http") || isIgnoredAsset(url)) return@forEach
            val type = when {
                tag.contains("video") -> MediaItemType.VIDEO
                url.lowercase().contains(".gif") -> MediaItemType.GIF
                else -> MediaItemType.IMAGE
            }
            items += ExtractedMediaItem(url = url, type = type)
        }

        return items.distinctBy { it.url }
    }

    private fun unescapeJsonUrl(raw: String): String =
        raw.replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("&amp;", "&")

    private fun isDirectMediaUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("i.redd.it") ||
            lower.contains("i.imgur.com") ||
            lower.endsWith(".jpg") ||
            lower.endsWith(".jpeg") ||
            lower.endsWith(".png") ||
            lower.endsWith(".webp") ||
            lower.endsWith(".gif")
    }

    private fun isIgnoredAsset(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("favicon") ||
            lower.contains("apple-touch-icon") ||
            lower.contains("sprite") ||
            lower.contains("1x1")
    }
}