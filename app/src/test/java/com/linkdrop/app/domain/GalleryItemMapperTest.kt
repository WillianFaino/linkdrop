package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.MediaItemType
import com.linkdrop.app.domain.model.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Test

class GalleryItemMapperTest {

    @Test
    fun `inferMediaType prioritizes gif and maps mime types accurately`() {
        assertEquals(MediaItemType.GIF, GalleryItemMapper.inferMediaType("image/gif", "AUTO"))
        assertEquals(MediaItemType.GIF, GalleryItemMapper.inferMediaType("video/mp4", "GIF"))
        assertEquals(MediaItemType.VIDEO, GalleryItemMapper.inferMediaType("video/mp4", "VIDEO"))
        assertEquals(MediaItemType.AUDIO, GalleryItemMapper.inferMediaType("audio/mp4", "AUDIO"))
        assertEquals(MediaItemType.IMAGE, GalleryItemMapper.inferMediaType("image/jpeg", "IMAGE_CAROUSEL"))
    }

    @Test
    fun `filter returns only matching media types`() {
        val items = listOf(
            GalleryMediaItem("1", "content://1", "A", SocialPlatform.INSTAGRAM, "video/mp4", MediaItemType.VIDEO, 1L),
            GalleryMediaItem("2", "content://2", "B", SocialPlatform.TWITTER_X, "image/gif", MediaItemType.GIF, 2L),
            GalleryMediaItem("3", "content://3", "C", SocialPlatform.REDDIT, "image/jpeg", MediaItemType.IMAGE, 3L)
        )
        assertEquals(3, GalleryItemMapper.filter(items, GalleryTypeFilter.ALL).size)
        assertEquals(listOf("2"), GalleryItemMapper.filter(items, GalleryTypeFilter.GIF).map { it.downloadId })
        assertEquals(listOf("3"), GalleryItemMapper.filter(items, GalleryTypeFilter.IMAGE).map { it.downloadId })
    }
}