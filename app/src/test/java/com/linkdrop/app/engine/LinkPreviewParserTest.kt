package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.MediaItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkPreviewParserTest {

    @Test
    fun `parseOEmbedJson extracts YouTube and TikTok metadata`() {
        val ytJson = """
            {
              "title": "Kotlin Multiplatform &amp; Compose",
              "author_name": "Android Developers",
              "thumbnail_url": "https://i.ytimg.com/vi/abc123/hqdefault.jpg"
            }
        """.trimIndent()
        val yt = LinkPreviewParser.parseOEmbedJson(ytJson, MediaItemType.VIDEO)
        assertNotNull(yt)
        assertEquals("Kotlin Multiplatform & Compose", yt!!.title)
        assertEquals("Android Developers", yt.uploader)
        assertEquals("https://i.ytimg.com/vi/abc123/hqdefault.jpg", yt.thumbnailUrl)
        assertEquals(MediaItemType.VIDEO, yt.mediaType)

        val ttJson = """
            {
              "title": "Dica rápida",
              "author_name": "creator_br",
              "thumbnail_url": "//p16-sign.tiktokcdn.com/thumb.jpeg"
            }
        """.trimIndent()
        val tt = LinkPreviewParser.parseOEmbedJson(ttJson, MediaItemType.VIDEO)
        assertNotNull(tt)
        assertEquals("https://p16-sign.tiktokcdn.com/thumb.jpeg", tt!!.thumbnailUrl)
    }

    @Test
    fun `parseFxTwitterPreview handles video, GIF, and multi-photo carousel`() {
        val videoJson = """
            {
              "tweet": {
                "text": "Novo lançamento hoje!\nSegunda linha",
                "author": { "name": "Twitter Dev", "screen_name": "TwitterDev" },
                "media": {
                  "videos": [
                    {
                      "url": "https://video.twimg.com/ext_tw_video/123/pu/vid/720x720/clip.mp4",
                      "thumbnail_url": "https://pbs.twimg.com/ext_tw_video_thumb/123/pu/img/thumb.jpg",
                      "duration": 14.8,
                      "type": "video"
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val video = LinkPreviewParser.parseFxTwitterPreview(videoJson)
        assertNotNull(video)
        assertEquals("Novo lançamento hoje!", video!!.title)
        assertEquals("Twitter Dev (@TwitterDev)", video.uploader)
        assertEquals(14L, video.durationSeconds)
        assertEquals(MediaItemType.VIDEO, video.mediaType)
        assertTrue(video.previewStreamUrl!!.endsWith(".mp4"))

        val gifJson = """
            {
              "tweet": {
                "text": "Reaction GIF",
                "author": { "screen_name": "gifuser" },
                "media": {
                  "videos": [
                    {
                      "url": "https://video.twimg.com/tweet_video/abc.mp4",
                      "thumbnail_url": "https://pbs.twimg.com/tweet_video_thumb/abc.jpg",
                      "type": "gif"
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val gif = LinkPreviewParser.parseFxTwitterPreview(gifJson)
        assertNotNull(gif)
        assertEquals(MediaItemType.GIF, gif!!.mediaType)

        val carouselJson = """
            {
              "tweet": {
                "text": "Fotos da viagem",
                "author": { "name": "Willian" },
                "media": {
                  "photos": [
                    { "url": "https://pbs.twimg.com/media/1.jpg" },
                    { "url": "https://pbs.twimg.com/media/2.jpg" },
                    { "url": "https://pbs.twimg.com/media/3.jpg" }
                  ]
                }
              }
            }
        """.trimIndent()
        val carousel = LinkPreviewParser.parseFxTwitterPreview(carouselJson)
        assertNotNull(carousel)
        assertEquals(MediaItemType.IMAGE, carousel!!.mediaType)
        assertEquals(3, carousel.itemCount)
        assertEquals("https://pbs.twimg.com/media/1.jpg", carousel.thumbnailUrl)
    }

    @Test
    fun `parseRedditPreview extracts reddit_video, gallery, and preview image`() {
        val redditVideoJson = """
            [
              {
                "data": {
                  "children": [
                    {
                      "data": {
                        "title": "Cool &amp; fast video",
                        "author": "dev_user",
                        "thumbnail": "https://b.thumbs.redditmedia.com/thumb.jpg",
                        "secure_media": {
                          "reddit_video": {
                            "fallback_url": "https://v.redd.it/xyz123/DASH_480.mp4?source=fallback",
                            "duration": 22
                          }
                        }
                      }
                    }
                  ]
                }
              }
            ]
        """.trimIndent()
        val video = LinkPreviewParser.parseRedditPreview(redditVideoJson)
        assertNotNull(video)
        assertEquals("Cool & fast video", video!!.title)
        assertEquals("u/dev_user", video.uploader)
        assertEquals(22L, video.durationSeconds)
        assertEquals(MediaItemType.VIDEO, video.mediaType)
        assertEquals("https://v.redd.it/xyz123/DASH_480.mp4?source=fallback", video.previewStreamUrl)

        val redditGalleryJson = """
            [
              {
                "data": {
                  "children": [
                    {
                      "data": {
                        "title": "Galeria",
                        "author": "photo_op",
                        "thumbnail": "default",
                        "gallery_data": {
                          "items": [
                            { "media_id": "m1" },
                            { "media_id": "m2" }
                          ]
                        },
                        "media_metadata": {
                          "m1": { "s": { "u": "https://preview.redd.it/m1.jpg?width=1080&amp;format=pjpg" } },
                          "m2": { "s": { "u": "https://preview.redd.it/m2.jpg?width=1080&amp;format=pjpg" } }
                        }
                      }
                    }
                  ]
                }
              }
            ]
        """.trimIndent()
        val gallery = LinkPreviewParser.parseRedditPreview(redditGalleryJson)
        assertNotNull(gallery)
        assertEquals(MediaItemType.IMAGE, gallery!!.mediaType)
        assertEquals(2, gallery.itemCount)
        assertEquals("https://preview.redd.it/m1.jpg?width=1080&format=pjpg", gallery.thumbnailUrl)
    }

    @Test
    fun `parseOpenGraphHtml handles attribute order, entities, ignored assets, and playable vs embed videos`() {
        val htmlDirectMp4 = """
            <html>
              <head>
                <meta content="Reel incrível &#39;2026&#39;" property="og:title" />
                <meta property="og:image" content="//cdn.example.com/favicon-32x32.png" />
                <meta property="twitter:image" content="//cdn.example.com/poster.jpg?w=720&amp;q=80" />
                <meta property="og:video:type" content="video/mp4" />
                <meta property="og:video:secure_url" content="https://cdn.example.com/clip.mp4?token=1" />
                <meta name="author" content="@criador" />
              </head>
            </html>
        """.trimIndent()
        val meta = LinkPreviewParser.parseOpenGraphHtml(htmlDirectMp4, "https://example.com/p/1")
        assertNotNull(meta)
        assertEquals("Reel incrível '2026'", meta!!.title)
        assertEquals("@criador", meta.uploader)
        assertEquals("https://cdn.example.com/poster.jpg?w=720&q=80", meta.thumbnailUrl)
        assertEquals("https://cdn.example.com/clip.mp4?token=1", meta.previewStreamUrl)
        assertEquals(MediaItemType.VIDEO, meta.mediaType)

        val htmlEmbed = """
            <html>
              <head>
                <title>Fallback   Page Title</title>
                <meta property="og:image" content="https://cdn.example.com/cover.png" />
                <meta property="og:video" content="https://www.youtube.com/embed/abc123" />
              </head>
            </html>
        """.trimIndent()
        val embedMeta = LinkPreviewParser.parseOpenGraphHtml(htmlEmbed)
        assertNotNull(embedMeta)
        assertEquals("Fallback Page Title", embedMeta!!.title)
        assertEquals("https://cdn.example.com/cover.png", embedMeta.thumbnailUrl)
        assertNull(embedMeta.previewStreamUrl)
        assertEquals(MediaItemType.IMAGE, embedMeta.mediaType)
    }

    @Test
    fun `selectPreviewFormat prefers muxed MP4 near 480p over HLS and 1080p, and falls back to video-only`() {
        val candidates = listOf(
            PreviewFormatCandidate("https://cdn.example.com/hls.m3u8", "m3u8", "avc1", "mp4a", 720),
            PreviewFormatCandidate("https://cdn.example.com/1080.mp4", "mp4", "avc1", "mp4a", 1080),
            PreviewFormatCandidate("https://cdn.example.com/480.webm", "webm", "vp9", "opus", 480),
            PreviewFormatCandidate("https://cdn.example.com/480.mp4", "mp4", "avc1", "mp4a", 480, mapOf("Referer" to "https://site.com")),
            PreviewFormatCandidate("https://cdn.example.com/360_vo.mp4", "mp4", "avc1", "none", 360)
        )
        val best = LinkPreviewParser.selectPreviewFormat(candidates, fallbackUrl = null)
        assertNotNull(best)
        assertEquals("https://cdn.example.com/480.mp4", best!!.first)
        assertEquals("https://site.com", best.second["Referer"])

        val videoOnlyFallback = listOf(
            PreviewFormatCandidate("https://cdn.example.com/dash.mpd", "mpd", "avc1", "mp4a", 480),
            PreviewFormatCandidate("https://cdn.example.com/720_vo.mp4", "mp4", "avc1", "none", 720),
            PreviewFormatCandidate("https://cdn.example.com/1080_vo.mp4", "mp4", "avc1", "none", 1080)
        )
        val voBest = LinkPreviewParser.selectPreviewFormat(videoOnlyFallback, fallbackUrl = "https://cdn.example.com/master.m3u8")
        assertNotNull(voBest)
        assertEquals("https://cdn.example.com/720_vo.mp4", voBest!!.first)

        assertNull(
            LinkPreviewParser.selectPreviewFormat(
                formats = listOf(PreviewFormatCandidate("https://cdn.example.com/audio.m4a", "m4a", "none", "mp4a", 0)),
                fallbackUrl = "https://cdn.example.com/playlist.m3u8"
            )
        )
    }

    @Test
    fun `inferDirectMediaPreview and isSafeWebUrl validate protocols and file extensions`() {
        assertTrue(LinkPreviewParser.isSafeWebUrl("https://example.com/a"))
        assertTrue(LinkPreviewParser.isSafeWebUrl("  HTTP://example.com/a "))
        assertFalse(LinkPreviewParser.isSafeWebUrl("javascript:alert(1)"))
        assertFalse(LinkPreviewParser.isSafeWebUrl("file:///sdcard/a.mp4"))

        val gif = LinkPreviewParser.inferDirectMediaPreview("https://cdn.example.com/funny.gif?size=2")
        assertNotNull(gif)
        assertEquals(MediaItemType.GIF, gif!!.mediaType)
        assertEquals("funny.gif", gif.title)
        assertEquals(gif.thumbnailUrl, gif.previewStreamUrl)

        val img = LinkPreviewParser.inferDirectMediaPreview("https://cdn.example.com/photo.webp")
        assertNotNull(img)
        assertEquals(MediaItemType.IMAGE, img!!.mediaType)
        assertNull(img.previewStreamUrl)

        val vid = LinkPreviewParser.inferDirectMediaPreview("https://cdn.example.com/clip.mp4")
        assertNotNull(vid)
        assertEquals(MediaItemType.VIDEO, vid!!.mediaType)
        assertEquals("https://cdn.example.com/clip.mp4", vid.previewStreamUrl)

        assertNull(LinkPreviewParser.inferDirectMediaPreview("https://x.com/user/status/123"))
    }
}
