package com.linkdrop.app.data.cookies

import android.content.Context
import android.webkit.CookieManager
import com.linkdrop.app.domain.model.SocialPlatform
import java.io.File

class CookieStore(private val context: Context) {

    val cookieFile: File
        get() = File(context.filesDir, "cookies.txt")

    fun hasCookies(): Boolean = cookieFile.exists() && cookieFile.length() > 0L

    fun loadAll(): List<NetscapeCookie> {
        if (!cookieFile.exists()) return emptyList()
        return runCatching { NetscapeCookieCodec.parse(cookieFile.readText()) }.getOrDefault(emptyList())
    }

    fun saveFromWebView(platform: SocialPlatform): Int {
        val manager = CookieManager.getInstance()
        manager.flush()

        val incoming = mutableListOf<NetscapeCookie>()
        platform.domains.forEach { domain ->
            val raw = manager.getCookie("https://$domain")
                ?: manager.getCookie("https://www.$domain")
            incoming += NetscapeCookieCodec.parseWebViewCookieHeader(domain, raw)
        }

        if (incoming.isEmpty()) return 0

        val merged = NetscapeCookieCodec.merge(loadAll(), incoming)
        cookieFile.writeText(NetscapeCookieCodec.serialize(merged))
        return incoming.size
    }

    fun importNetscapeText(text: String): Int {
        val parsed = NetscapeCookieCodec.parse(text)
        if (parsed.isEmpty()) return 0
        val merged = NetscapeCookieCodec.merge(loadAll(), parsed)
        cookieFile.writeText(NetscapeCookieCodec.serialize(merged))
        return parsed.size
    }

    fun exportNetscapeText(): String {
        return if (cookieFile.exists()) cookieFile.readText() else NetscapeCookieCodec.serialize(emptyList())
    }

    fun clearAll() {
        runCatching {
            if (cookieFile.exists()) cookieFile.delete()
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
    }

    fun cookieHeaderForUrl(url: String): String? {
        return NetscapeCookieCodec.buildCookieHeaderForUrl(loadAll(), url)
    }

    fun cookieCountForPlatform(platform: SocialPlatform): Int {
        val all = loadAll()
        return all.count { c ->
            val clean = c.domain.lowercase().removePrefix(".")
            platform.domains.any { d -> clean == d || clean.endsWith(".$d") }
        }
    }
}