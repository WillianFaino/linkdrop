package com.linkdrop.app.data.cookies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetscapeCookieCodecTest {

    @Test
    fun `round-trip serialize and parse preserves netscape cookies`() {
        val cookies = NetscapeCookieCodec.parseWebViewCookieHeader(
            domain = "instagram.com",
            rawCookieHeader = "sessionid=abc123; csrftoken=xyz789"
        )
        assertEquals(2, cookies.size)

        val serialized = NetscapeCookieCodec.serialize(cookies)
        assertTrue(serialized.startsWith("# Netscape HTTP Cookie File"))

        val parsed = NetscapeCookieCodec.parse(serialized)
        assertEquals(2, parsed.size)
        assertEquals(".instagram.com", parsed[0].domain)
        assertEquals("sessionid", parsed[0].name)
        assertEquals("abc123", parsed[0].value)
    }

    @Test
    fun `buildCookieHeaderForUrl matches subdomains and merges updates`() {
        val old = NetscapeCookieCodec.parseWebViewCookieHeader("x.com", "auth_token=old; ct0=111")
        val updated = NetscapeCookieCodec.parseWebViewCookieHeader("x.com", "auth_token=new")
        val merged = NetscapeCookieCodec.merge(old, updated)

        val header = NetscapeCookieCodec.buildCookieHeaderForUrl(merged, "https://api.x.com/2/post")
        assertEquals("auth_token=new; ct0=111", header)
    }
}