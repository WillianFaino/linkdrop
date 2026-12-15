package com.linkdrop.app.data.storage

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import com.linkdrop.app.domain.model.MediaItemType
import java.io.File

data class SavedMediaResult(
    val uri: Uri,
    val mimeType: String,
    val displayName: String
)

class MediaStoreSaver(private val context: Context) {

    fun saveToGallery(
        sourceFile: File,
        type: MediaItemType,
        rootFolderName: String
    ): SavedMediaResult {
        val sanitizedRoot = rootFolderName.trim().ifBlank { "LinkDrop" }
        val ext = sourceFile.extension.lowercase().ifBlank { defaultExtension(type) }
        val mimeType = resolveMimeType(ext, type)
        val displayName = sanitizeFileName(sourceFile.nameWithoutExtension) + ".$ext"

        val relativeDir = when (type) {
            MediaItemType.VIDEO -> "${Environment.DIRECTORY_MOVIES}/$sanitizedRoot/${type.folderName}"
            MediaItemType.AUDIO -> "${Environment.DIRECTORY_MUSIC}/$sanitizedRoot/${type.folderName}"
            MediaItemType.GIF,
            MediaItemType.IMAGE -> "${Environment.DIRECTORY_PICTURES}/$sanitizedRoot/${type.folderName}"
        }

        val collection = when (type) {
            MediaItemType.VIDEO ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                }
            MediaItemType.AUDIO ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                }
            MediaItemType.GIF,
            MediaItemType.IMAGE ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Não foi possível criar entrada no MediaStore para $displayName")

        try {
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Não foi possível abrir OutputStream para $uri")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val publish = ContentValues().apply {
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                }
                resolver.update(uri, publish, null, null)
            }

            return SavedMediaResult(uri = uri, mimeType = mimeType, displayName = displayName)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private fun resolveMimeType(ext: String, type: MediaItemType): String {
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)?.let { return it }
        return when (type) {
            MediaItemType.VIDEO -> "video/mp4"
            MediaItemType.AUDIO -> if (ext == "mp3") "audio/mpeg" else "audio/mp4"
            MediaItemType.GIF -> "image/gif"
            MediaItemType.IMAGE -> "image/jpeg"
        }
    }

    private fun defaultExtension(type: MediaItemType): String = when (type) {
        MediaItemType.VIDEO -> "mp4"
        MediaItemType.AUDIO -> "m4a"
        MediaItemType.GIF -> "gif"
        MediaItemType.IMAGE -> "jpg"
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim()
            .take(80)
            .ifBlank { "linkdrop_${System.currentTimeMillis()}" }
    }
}