package com.linkdrop.app.domain

import com.linkdrop.app.domain.model.DownloadStatus
import com.linkdrop.app.domain.model.SocialPlatform

enum class HistoryStatusFilter(val label: String) {
    ALL("Todos"),
    COMPLETED("Concluídos"),
    FAILED("Falhos")
}

data class HistoryEntry(
    val id: String,
    val title: String,
    val url: String,
    val platform: SocialPlatform,
    val status: DownloadStatus
)

object HistoryFilter {
    fun filter(
        entries: List<HistoryEntry>,
        query: String,
        statusFilter: HistoryStatusFilter,
        platformFilter: SocialPlatform?
    ): List<HistoryEntry> {
        val q = query.trim().lowercase()
        return entries.filter { entry ->
            val matchesQuery = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.url.lowercase().contains(q) ||
                entry.platform.displayName.lowercase().contains(q)

            val matchesStatus = when (statusFilter) {
                HistoryStatusFilter.ALL -> true
                HistoryStatusFilter.COMPLETED -> entry.status == DownloadStatus.COMPLETED
                HistoryStatusFilter.FAILED ->
                    entry.status == DownloadStatus.FAILED || entry.status == DownloadStatus.CANCELLED
            }

            val matchesPlatform = platformFilter == null || entry.platform == platformFilter

            matchesQuery && matchesStatus && matchesPlatform
        }
    }
}