package com.linkdrop.app.data.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GithubReleaseCheckerTest {

    @Test
    fun `isNewerVersion compares semantic versions accurately`() {
        assertTrue(GithubReleaseParser.isNewerVersion("0.1.0", "v0.1.1"))
        assertTrue(GithubReleaseParser.isNewerVersion("0.1.0", "0.2.0"))
        assertFalse(GithubReleaseParser.isNewerVersion("0.2.0", "v0.2.0"))
        assertFalse(GithubReleaseParser.isNewerVersion("0.2.0", "v0.1.9"))
    }

    @Test
    fun `parseLatestReleaseJson prefers arm64 apk asset`() {
        val json = """
        {
          "tag_name": "v0.2.0",
          "html_url": "https://github.com/WillianFaino/linkdrop/releases/tag/v0.2.0",
          "body": "Melhorias no GIF",
          "assets": [
            { "name": "linkdrop-x86_64.apk", "browser_download_url": "https://example.com/x86.apk" },
            { "name": "linkdrop-arm64-v8a.apk", "browser_download_url": "https://example.com/arm64.apk" }
          ]
        }
        """.trimIndent()

        val info = GithubReleaseParser.parseLatestReleaseJson(json, "0.1.0")
        assertNotNull(info)
        assertTrue(info!!.isNewer)
        assertEquals("https://example.com/arm64.apk", info.apkDownloadUrl)
    }
}