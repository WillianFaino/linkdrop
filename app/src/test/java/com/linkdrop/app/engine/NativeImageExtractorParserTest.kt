package com.linkdrop.app.engine

import com.linkdrop.app.domain.model.MediaItemType
import org.junit.Assert.assertEquals
import org.junit.Test

class NativeImageExtractorParserTest {

    @Test
    fun `parseRedditJson extracts ordered gallery images and gifs`() {
        val sample = """
        [
          {
            "data": {
              "children": [
                {
                  "data": {
                    "gallery_data": {
                      "items": [
                        { "media_id": "img1" },
                        { "media_id": "gif2" }
                      ]
                    },
                    "media_metadata": {
                      "img1": {
                        "m": "image/jpg",
                        "s": { "u": "https://preview.redd.it/one.jpg?auto=webp&amp;s=123" }
                      },
                      "gif2": {
                        "m": "image/gif",
                        "s": { "gif": "https://i.redd.it/two.gif" }
                      }
                    }
                  }
                }
              ]
            }
          }
        ]
        """.trimIndent()

        val items = NativeImageExtractorParser.parseRedditJson(sample)
        assertEquals(2, items.size)
        assertEquals("https://preview.redd.it/one.jpg?auto=webp&s=123", items[0].url)
        assertEquals(MediaItemType.IMAGE, items[0].type)
        assertEquals("https://i.redd.it/two.gif", items[1].url)
        assertEquals(MediaItemType.GIF, items[1].type)
    }

    @Test
    fun `parseFxTwitterJson extracts multi-photo and gif tweets`() {
        val sample = """
        {
          "tweet": {
            "media": {
              "photos": [
                { "url": "https://pbs.twimg.com/media/A.jpg" },
                { "url": "https://pbs.twimg.com/media/B.jpg" }
              ],
              "videos": [
                { "url": "https://video.twimg.com/tweet_video/C.mp4", "type": "gif" }
              ]
            }
          }
        }
        """.trimIndent()

        val items = NativeImageExtractorParser.parseFxTwitterJson(sample)
        assertEquals(3, items.size)
        assertEquals(MediaItemType.IMAGE, items[0].type)
        assertEquals(MediaItemType.IMAGE, items[1].type)
        assertEquals(MediaItemType.GIF, items[2].type)
    }

    @Test
    fun `parseHtmlMedia extracts instagram display_url and falls back to opengraph`() {
        val igHtml = """<script>{"display_url":"https:\/\/scontent.cdninstagram.com\/v\/pic1.jpg?_nc_ht=scontent\u0026oe=123"}</script>"""
        val igItems = NativeImageExtractorParser.parseHtmlMedia(igHtml)
        assertEquals(1, igItems.size)
        assertEquals("https://scontent.cdninstagram.com/v/pic1.jpg?_nc_ht=scontent&oe=123", igItems[0].url)

        val ogHtml = """<html><head><meta property="og:image" content="https://example.com/cover.png" /></head></html>"""
        val ogItems = NativeImageExtractorParser.parseHtmlMedia(ogHtml)
        assertEquals(1, ogItems.size)
        assertEquals("https://example.com/cover.png", ogItems[0].url)
    }
}