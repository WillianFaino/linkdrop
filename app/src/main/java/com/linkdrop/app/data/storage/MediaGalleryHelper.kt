package com.linkdrop.app.data.storage

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object MediaGalleryHelper {

    suspend fun exists(context: Context, uriString: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.query(uri, arrayOf("_id"), null, null, null)?.use { cursor ->
                cursor.moveToFirst()
            } ?: false
        }.getOrDefault(false)
    }

    suspend fun loadVideoThumbnail(context: Context, uriString: String): Bitmap? =
        withContext(Dispatchers.IO) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    context.contentResolver.loadThumbnail(uri, Size(480, 480), null)
                }.getOrNull()?.let { return@withContext it }
            }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(0)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

    fun shareMedia(context: Context, uriString: String, mimeType: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            val resolvedMime = mimeType.ifBlank { "*/*" }
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = resolvedMime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(context.contentResolver, "LinkDrop Media", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Compartilhar mídia"))
        }.onFailure {
            Toast.makeText(context, "Não foi possível compartilhar o arquivo", Toast.LENGTH_SHORT).show()
        }
    }

    fun openMedia(context: Context, uriString: String, mimeType: String) {
        runCatching {
            val uri = Uri.parse(uriString)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType.ifBlank { "*/*" })
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Abrir mídia"))
        }.onFailure {
            Toast.makeText(context, "Não foi possível abrir o arquivo", Toast.LENGTH_SHORT).show()
        }
    }

    fun isSafeWebUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        return lower.startsWith("http://") || lower.startsWith("https://")
    }

    fun openUrl(context: Context, url: String): Boolean {
        val trimmed = url.trim()
        if (!isSafeWebUrl(trimmed)) {
            Toast.makeText(context, "Link inválido para abrir no navegador", Toast.LENGTH_SHORT).show()
            return false
        }
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.onFailure {
            Toast.makeText(context, "Não foi possível abrir o link", Toast.LENGTH_SHORT).show()
        }.getOrDefault(false)
    }

    suspend fun deleteMedia(context: Context, uriString: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(uriString)
            context.contentResolver.delete(uri, null, null) > 0
        }.getOrDefault(false)
    }
}