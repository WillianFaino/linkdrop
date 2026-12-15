package com.linkdrop.app.data.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val releaseUrl: String,
    val apkDownloadUrl: String?,
    val notes: String,
    val isNewer: Boolean
)

object GithubReleaseParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun isNewerVersion(currentVersion: String, latestTag: String): Boolean {
        val current = parseVersionTuple(currentVersion)
        val latest = parseVersionTuple(latestTag)
        val maxLen = maxOf(current.size, latest.size)
        for (i in 0 until maxLen) {
            val c = current.getOrElse(i) { 0 }
            val l = latest.getOrElse(i) { 0 }
            if (l > c) return true
            if (l < c) return false
        }
        return false
    }

    fun parseVersionTuple(raw: String): List<Int> {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("-")
        return cleaned.split(".")
            .mapNotNull { it.toIntOrNull() }
            .ifEmpty { listOf(0) }
    }

    fun parseLatestReleaseJson(rawJson: String, currentVersion: String): ReleaseInfo? {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull()?.jsonObject ?: return null
        val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull ?: return null
        val htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val notes = root["body"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val assets = root["assets"] as? JsonArray

        val apkUrls = assets?.mapNotNull { asset ->
            val obj = asset.jsonObject
            val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = obj["browser_download_url"]?.jsonPrimitive?.contentOrNull
            if (name.endsWith(".apk", ignoreCase = true) && !url.isNullOrBlank()) name to url else null
        }.orEmpty()

        val preferredApk = apkUrls.firstOrNull { it.first.contains("arm64", ignoreCase = true) }?.second
            ?: apkUrls.firstOrNull { it.first.contains("universal", ignoreCase = true) }?.second
            ?: apkUrls.firstOrNull()?.second

        return ReleaseInfo(
            tagName = tagName,
            releaseUrl = htmlUrl,
            apkDownloadUrl = preferredApk,
            notes = notes,
            isNewer = isNewerVersion(currentVersion, tagName)
        )
    }
}

class GithubReleaseChecker {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(repoSlug: String, currentVersion: String): Result<ReleaseInfo> =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "https://api.github.com/repos/$repoSlug/releases/latest"
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "LinkDrop-Android")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (response.code == 404) {
                        throw IllegalStateException("Nenhuma release publicada ainda em $repoSlug.")
                    }
                    if (!response.isSuccessful) {
                        throw IllegalStateException("GitHub API respondeu HTTP ${response.code}.")
                    }
                    val body = response.body?.string().orEmpty()
                    GithubReleaseParser.parseLatestReleaseJson(body, currentVersion)
                        ?: throw IllegalStateException("Resposta de release inválida.")
                }
            }
        }
}