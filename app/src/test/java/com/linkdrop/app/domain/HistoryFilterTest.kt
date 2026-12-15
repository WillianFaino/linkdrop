package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.SocialPlatform
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryFilterTest {

    private val sample = listOf(
        HistoryEntry("1", "Reel receita", "https://instagram.com/reel/1", SocialPlatform.INSTAGRAM, DownloadStatus.COMPLETED),
        HistoryEntry("2", "Video longo", "https://youtu.be/abc", SocialPlatform.YOUTUBE, DownloadStatus.FAILED),
        HistoryEntry("3", "Meme gato", "https://x.com/user/status/9", SocialPlatform.TWITTER_X, DownloadStatus.CANCELLED)
    )

    @Test
    fun `filter matches query across title, url, and platform`() {
        assertEquals(listOf("1"), HistoryFilter.filter(sample, "receita", HistoryStatusFilter.ALL, null).map { it.id })
        assertEquals(listOf("2"), HistoryFilter.filter(sample, "youtu.be", HistoryStatusFilter.ALL, null).map { it.id })
        assertEquals(listOf("3"), HistoryFilter.filter(sample, "twitter", HistoryStatusFilter.ALL, null).map { it.id })
    }

    @Test
    fun `filter combines status and platform filters`() {
        assertEquals(listOf("1"), HistoryFilter.filter(sample, "", HistoryStatusFilter.COMPLETED, null).map { it.id })
        assertEquals(listOf("2", "3"), HistoryFilter.filter(sample, "", HistoryStatusFilter.FAILED, null).map { it.id })
        assertEquals(listOf("2"), HistoryFilter.filter(sample, "", HistoryStatusFilter.FAILED, SocialPlatform.YOUTUBE).map { it.id })
    }
}