package com.linkdrop.app.data.update

import java.io.File
import java.util.Locale

object ApkUpdaterUtils {

    fun formatMegabytes(bytes: Long): String {
        val mb = bytes.coerceAtLeast(0L) / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun calculateProgress(downloadedBytes: Long, totalBytes: Long): Float {
        if (totalBytes <= 0L) return 0f
        return (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
    }

    fun cleanupUpdateDirectory(dir: File): Int {
        if (!dir.exists() || !dir.isDirectory) return 0
        var removed = 0
        dir.listFiles()?.forEach { file ->
            if (file.deleteRecursively()) {
                removed++
            }
        }
        return removed
    }
}