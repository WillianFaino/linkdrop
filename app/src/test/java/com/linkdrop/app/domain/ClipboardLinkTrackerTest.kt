package com.linkdrop.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ClipboardLinkTrackerTest {

    @Before
    fun setUp() {
        ClipboardLinkTracker.reset()
    }

    @Test
    fun `extractCandidate returns first url and suppresses duplicates after markHandled or dismiss`() {
        val url = "https://www.instagram.com/reel/XYZ123/"
        assertEquals(url, ClipboardLinkTracker.extractCandidate("Confira: $url"))

        ClipboardLinkTracker.markHandled(url)
        assertNull(ClipboardLinkTracker.extractCandidate("Confira: $url"))

        val secondUrl = "https://x.com/user/status/999"
        assertEquals(secondUrl, ClipboardLinkTracker.extractCandidate(secondUrl))

        ClipboardLinkTracker.dismiss(secondUrl)
        assertNull(ClipboardLinkTracker.extractCandidate(secondUrl))
    }

    @Test
    fun `extractCandidate ignores non-url clipboard text`() {
        assertNull(ClipboardLinkTracker.extractCandidate(null))
        assertNull(ClipboardLinkTracker.extractCandidate("   "))
        assertNull(ClipboardLinkTracker.extractCandidate("chave pix aleatoria sem link"))
    }
}