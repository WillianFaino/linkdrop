package com.linkdrop.app.domain

object ClipboardLinkTracker {
    private var lastHandledOrDismissedUrl: String? = null

    fun extractCandidate(rawClipboardText: String?): String? {
        if (rawClipboardText.isNullOrBlank()) return null
        val firstUrl = UrlParser.extractUrls(rawClipboardText).firstOrNull() ?: return null
        return if (firstUrl == lastHandledOrDismissedUrl) null else firstUrl
    }

    fun markHandled(url: String) {
        lastHandledOrDismissedUrl = url
    }

    fun dismiss(url: String) {
        lastHandledOrDismissedUrl = url
    }

    fun reset() {
        lastHandledOrDismissedUrl = null
    }
}