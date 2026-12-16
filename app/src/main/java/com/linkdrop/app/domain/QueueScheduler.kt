package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.DownloadStatus

data class QueueSnapshotItem(
    val id: String,
    val status: DownloadStatus,
    val priority: Int,
    val createdAt: Long
)

data class QueueSummary(
    val activeCount: Int,
    val waitingCount: Int,
    val pausedCount: Int,
    val failedCount: Int
) {
    fun formatBanner(): String = buildList {
        if (activeCount > 0) add("$activeCount baixando")
        if (waitingCount > 0) add("$waitingCount aguardando")
        if (pausedCount > 0) add("$pausedCount pausados")
        if (failedCount > 0) add("$failedCount falharam")
    }.joinToString(" · ").ifBlank { "Fila pronta" }
}

object QueueScheduler {

    fun summarize(items: List<QueueSnapshotItem>): QueueSummary {
        var active = 0
        var waiting = 0
        var paused = 0
        var failed = 0
        items.forEach { item ->
            when {
                item.status.isActive -> active++
                item.status == DownloadStatus.WAITING -> waiting++
                item.status == DownloadStatus.PAUSED -> paused++
                item.status == DownloadStatus.FAILED -> failed++
            }
        }
        return QueueSummary(active, waiting, paused, failed)
    }

    fun selectNextToStart(
        items: List<QueueSnapshotItem>,
        maxConcurrent: Int,
        isQueuePaused: Boolean
    ): List<String> {
        if (isQueuePaused) return emptyList()
        val limit = maxConcurrent.coerceIn(1, 5)
        val currentlyActive = items.count { it.status.isActive }
        val availableSlots = (limit - currentlyActive).coerceAtLeast(0)
        if (availableSlots == 0) return emptyList()

        return items.asSequence()
            .filter { it.status == DownloadStatus.WAITING }
            .sortedWith(compareByDescending<QueueSnapshotItem> { it.priority }.thenBy { it.createdAt })
            .take(availableSlots)
            .map { it.id }
            .toList()
    }
}