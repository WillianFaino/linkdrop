package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlParserTest {

    @Test
    fun `extractUrls finds multiple links inside messy social captions`() {
        val raw = "Olha esse reel https://www.instagram.com/reel/ABC123/?igsh=xyz, e esse post (https://x.com/user/status/999)!"
        val urls = UrlParser.extractUrls(raw)
        assertEquals(
            listOf(
                "https://www.instagram.com/reel/ABC123/?igsh=xyz",
                "https://x.com/user/status/999"
            ),
            urls
        )
    }

    @Test
    fun `extractUrls deduplicates repeated links`() {
        val raw = "https://youtu.be/dQw4w9WgXcQ e de novo https://youtu.be/dQw4w9WgXcQ"
        assertEquals(listOf("https://youtu.be/dQw4w9WgXcQ"), UrlParser.extractUrls(raw))
    }

    @Test
    fun `detectPlatform identifies supported social networks`() {
        assertEquals(SocialPlatform.INSTAGRAM, UrlParser.detectPlatform("https://www.instagram.com/p/123"))
        assertEquals(SocialPlatform.TIKTOK, UrlParser.detectPlatform("https://vm.tiktok.com/ZM123/"))
        assertEquals(SocialPlatform.TWITTER_X, UrlParser.detectPlatform("https://x.com/dev/status/42"))
        assertEquals(SocialPlatform.YOUTUBE, UrlParser.detectPlatform("https://youtu.be/abc"))
        assertEquals(SocialPlatform.REDDIT, UrlParser.detectPlatform("https://www.reddit.com/r/pics/comments/1/test/"))
        assertEquals(SocialPlatform.FACEBOOK, UrlParser.detectPlatform("https://fb.watch/xyz/"))
        assertEquals(SocialPlatform.THREADS, UrlParser.detectPlatform("https://www.threads.net/@user/post/123"))
        assertEquals(SocialPlatform.GENERIC, UrlParser.detectPlatform("https://example.org/video.mp4"))
    }

    @Test
    fun `isLikelyImageOnlyUrl flags reddit galleries and direct images`() {
        assertTrue(UrlParser.isLikelyImageOnlyUrl("https://www.reddit.com/r/pics/gallery/123abc"))
        assertTrue(UrlParser.isLikelyImageOnlyUrl("https://cdn.example.com/photo.webp"))
    }
}