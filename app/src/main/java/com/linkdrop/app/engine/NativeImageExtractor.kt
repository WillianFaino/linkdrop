package com.linkdrop.app.engine

import com.linkdrop.app.domain.UrlParser
import com.linkdrop.app.domain.model.ExtractedMediaItem
import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.SocialPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URI
import java.util.concurrent.TimeUnit

data class DownloadedNativeFile(
    val file: File,
    val type: MediaItemType
)

class NativeImageExtractor(
    private val cookieHeaderProvider: (String) -> String?
) {
    private val client = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    suspend fun extractAndDownload(
        url: String,
        outputDir: File,
        onProgress: (Float, String) -> Unit
    ): List<DownloadedNativeFile> = withContext(Dispatchers.IO) {
        if (!outputDir.exists()) outputDir.mkdirs()

        onProgress(10f, "Buscando mídia...")
        val items = resolveMediaItems(url)
        if (items.isEmpty()) {
            throw IllegalStateException("Nenhuma imagem ou carrossel encontrado neste link.")
        }

        val downloaded = mutableListOf<DownloadedNativeFile>()
        items.forEachIndexed { index, item ->
            val pct = 20f + (index.toFloat() / items.size.toFloat()) * 75f
            onProgress(pct, "Baixando item ${index + 1} de ${items.size}...")
            val file = downloadSingleFile(item, outputDir, index + 1)
            if (file != null) {
                downloaded += DownloadedNativeFile(file = file, type = item.type)
            }
        }

        if (downloaded.isEmpty()) {
            throw IllegalStateException("Não foi possível baixar os arquivos de imagem encontrados.")
        }

        onProgress(100f, "Concluído")
        downloaded
    }

    private fun resolveMediaItems(url: String): List<ExtractedMediaItem> {
        val platform = UrlParser.detectPlatform(url)
        return when (platform) {
            SocialPlatform.REDDIT -> resolveReddit(url)
            SocialPlatform.TWITTER_X -> resolveTwitterX(url)
            else -> resolveViaHtml(url)
        }
    }

    private fun resolveReddit(url: String): List<ExtractedMediaItem> {
        val resolvedUrl = followRedirect(url)
        val clean = resolvedUrl.substringBefore("?").trimEnd('/')
        val jsonUrl = if (clean.endsWith(".json")) clean else "$clean.json"
        val body = fetchText(jsonUrl, cookieUrl = resolvedUrl) ?: return emptyList()
        val parsed = NativeImageExtractorParser.parseRedditJson(body)
        return if (parsed.isNotEmpty()) parsed else resolveViaHtml(resolvedUrl)
    }

    private fun resolveTwitterX(url: String): List<ExtractedMediaItem> {
        val statusMatch = Regex("""(?:x|twitter)\.com/([^/]+)/status/(\d+)""", RegexOption.IGNORE_CASE)
            .find(url)
        if (statusMatch != null) {
            val user = statusMatch.groupValues[1]
            val id = statusMatch.groupValues[2]
            val apiUrl = "https://api.fxtwitter.com/$user/status/$id"
            val body = fetchText(apiUrl, cookieUrl = null)
            if (!body.isNullOrBlank()) {
                val parsed = NativeImageExtractorParser.parseFxTwitterJson(body)
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return resolveViaHtml(url)
    }

    private fun resolveViaHtml(url: String): List<ExtractedMediaItem> {
        val html = fetchText(url, cookieUrl = url) ?: return emptyList()
        return NativeImageExtractorParser.parseHtmlMedia(html)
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
            client.newCall(builder.build()).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        }.getOrNull()
    }

    private fun downloadSingleFile(
        item: ExtractedMediaItem,
        outputDir: File,
        index: Int
    ): File? {
        val builder = Request.Builder()
            .url(item.url)
            .header("User-Agent", DESKTOP_UA)
        cookieHeaderProvider(item.url)?.takeIf { it.isNotBlank() }?.let {
            builder.header("Cookie", it)
        }

        return runCatching {
            client.newCall(builder.build()).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body ?: return null
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val ext = inferExtension(item.url, contentType, item.type)
                val fileName = item.suggestedFilename?.substringBeforeLast('.')
                    ?.plus(".$ext")
                    ?: "linkdrop_${System.currentTimeMillis()}_$index.$ext"
                val outFile = File(outputDir, fileName)
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                outFile.takeIf { it.exists() && it.length() > 0L }
            }
        }.getOrNull()
    }

    private fun inferExtension(url: String, contentType: String, type: MediaItemType): String {
        val path = runCatching { URI(url).path.orEmpty().lowercase() }.getOrDefault("")
        return when {
            contentType.contains("gif") || path.endsWith(".gif") || type == MediaItemType.GIF -> "gif"
            contentType.contains("png") || path.endsWith(".png") -> "png"
            contentType.contains("webp") || path.endsWith(".webp") -> "webp"
            contentType.contains("mp4") || path.endsWith(".mp4") || type == MediaItemType.VIDEO -> "mp4"
            else -> "jpg"
        }
    }

    companion object {
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}