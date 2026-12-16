package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSchedulerTest {

    private val sample = listOf(
        QueueSnapshotItem("a", DownloadStatus.DOWNLOADING, priority = 0, createdAt = 100L),
        QueueSnapshotItem("b", DownloadStatus.WAITING, priority = 0, createdAt = 200L),
        QueueSnapshotItem("c", DownloadStatus.WAITING, priority = 5, createdAt = 300L),
        QueueSnapshotItem("d", DownloadStatus.WAITING, priority = 0, createdAt = 400L),
        QueueSnapshotItem("e", DownloadStatus.FAILED, priority = 0, createdAt = 500L)
    )

    @Test
    fun `summarize counts active, waiting, paused, and failed accurately`() {
        val summary = QueueScheduler.summarize(sample)
        assertEquals(1, summary.activeCount)
        assertEquals(3, summary.waitingCount)
        assertEquals(0, summary.pausedCount)
        assertEquals(1, summary.failedCount)
        assertEquals("1 baixando · 3 aguardando · 1 falharam", summary.formatBanner())
    }

    @Test
    fun `selectNextToStart enforces concurrency cap and priority order`() {
        val next = QueueScheduler.selectNextToStart(sample, maxConcurrent = 3, isQueuePaused = false)
        assertEquals(listOf("c", "b"), next)
    }

    @Test
    fun `selectNextToStart returns empty when queue is paused or full`() {
        assertTrue(QueueScheduler.selectNextToStart(sample, maxConcurrent = 3, isQueuePaused = true).isEmpty())
        assertTrue(QueueScheduler.selectNextToStart(sample, maxConcurrent = 1, isQueuePaused = false).isEmpty())
    }
}