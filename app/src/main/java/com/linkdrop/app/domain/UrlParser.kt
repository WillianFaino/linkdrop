package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.SocialPlatform
import java.net.URI

object UrlParser {
    private val urlRegex = Regex("""https?://[^\s<>"'\]\)]+""", RegexOption.IGNORE_CASE)
    private val trailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '"', '\'')

    fun extractUrls(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        return urlRegex.findAll(rawText)
            .map { match -> match.value.trimEnd(*trailingPunctuation) }
            .filter { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }
            .distinct()
            .toList()
    }

    fun detectPlatform(url: String): SocialPlatform {
        val host = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            ?: return SocialPlatform.GENERIC

        return SocialPlatform.entries.firstOrNull { platform ->
            platform != SocialPlatform.GENERIC && platform.domains.any { domain ->
                host == domain || host.endsWith(".$domain")
            }
        } ?: SocialPlatform.GENERIC
    }

    fun isLikelyImageOnlyUrl(url: String): Boolean {
        val lower = url.lowercase()
        val platform = detectPlatform(url)
        if (platform == SocialPlatform.REDDIT && lower.contains("/gallery/")) return true
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")) {
            return true
        }
        return false
    }
}
