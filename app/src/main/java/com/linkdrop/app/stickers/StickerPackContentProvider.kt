package com.linkdrop.app.stickers

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.linkdrop.app.BuildConfig
import com.linkdrop.app.data.db.LinkDropDatabase
import com.linkdrop.app.data.db.StickerPackEntity
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.FileNotFoundException

class StickerPackContentProvider : ContentProvider() {

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private lateinit var authority: String

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        authority = "${BuildConfig.APPLICATION_ID}.stickercontentprovider"
        matcher.addURI(authority, METADATA, CODE_METADATA)
        matcher.addURI(authority, "$METADATA/*", CODE_METADATA_ONE)
        matcher.addURI(authority, "$STICKERS/*", CODE_STICKERS)
        matcher.addURI(authority, "$STICKERS_ASSET/*/*", CODE_STICKER_ASSET)
        return ctx.applicationContext != null
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val dao = LinkDropDatabase.getInstance(ctx).stickerDao()

        return when (matcher.match(uri)) {
            CODE_METADATA -> {
                val packs = runBlocking { dao.getAllPacksOnce() }
                buildPacksCursor(uri, packs)
            }
            CODE_METADATA_ONE -> {
                val packId = uri.lastPathSegment ?: return buildPacksCursor(uri, emptyList())
                val pack = runBlocking { dao.getPackById(packId) }
                buildPacksCursor(uri, listOfNotNull(pack))
            }
            CODE_STICKERS -> {
                val packId = uri.lastPathSegment ?: return null
                val items = runBlocking { dao.getStickersInPackOnce(packId) }
                val cursor = MatrixCursor(STICKER_COLUMNS)
                items.forEach { item ->
                    cursor.addRow(
                        arrayOf<Any>(
                            item.fileName,
                            item.emojis.ifBlank { "✨,😂" },
                            "",
                            item.soundFileName.orEmpty()
                        )
                    )
                }
                cursor.setNotificationUri(ctx.contentResolver, uri)
                cursor
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != CODE_STICKER_ASSET) return null
        val pfd = openFile(uri, mode)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val file = resolveAssetFile(uri)
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun resolveAssetFile(uri: Uri): File {
        if (matcher.match(uri) != CODE_STICKER_ASSET) {
            throw FileNotFoundException("Invalid sticker asset URI: $uri")
        }
        val segments = uri.pathSegments
        if (segments.size != 3) {
            throw FileNotFoundException("Invalid sticker asset URI: $uri")
        }
        val packId = segments[1]
        val fileName = segments[2]
        if (
            packId.isBlank() ||
            fileName.isBlank() ||
            packId.contains("..") ||
            packId.contains('/') ||
            packId.contains('\\') ||
            fileName.contains("..") ||
            fileName.contains('/') ||
            fileName.contains('\\')
        ) {
            throw FileNotFoundException("Unsafe sticker asset URI: $uri")
        }
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val file = File(File(File(ctx.filesDir, "stickers"), packId), fileName)
        if (!file.exists()) {
            throw FileNotFoundException("Sticker asset not found: ${file.absolutePath}")
        }
        return file
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        CODE_METADATA -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
        CODE_METADATA_ONE -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
        CODE_STICKERS -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
        CODE_STICKER_ASSET -> {
            val name = uri.lastPathSegment.orEmpty()
            when {
                name.endsWith(".png", ignoreCase = true) -> "image/png"
                name.endsWith(".opus", ignoreCase = true) -> "audio/ogg"
                name.endsWith(".m4a", ignoreCase = true) -> "audio/mp4"
                else -> "image/webp"
            }
        }
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun buildPacksCursor(uri: Uri, packs: List<StickerPackEntity>): Cursor {
        val cursor = MatrixCursor(METADATA_COLUMNS)
        packs.forEach { p ->
            cursor.addRow(
                arrayOf<Any>(
                    p.id,
                    p.name.trim().ifBlank { "Minhas Figurinhas" }.take(128),
                    p.publisher.trim().ifBlank { "LinkDrop" }.take(128),
                    p.trayIconFile,
                    "",
                    "",
                    "",
                    "",
                    "",
                    "",
                    p.imageDataVersion.toString(),
                    0,
                    if (p.isAnimated) 1 else 0
                )
            )
        }
        context?.contentResolver?.let { cursor.setNotificationUri(it, uri) }
        return cursor
    }

    companion object {
        private const val METADATA = "metadata"
        private const val STICKERS = "stickers"
        private const val STICKERS_ASSET = "stickers_asset"
        private const val CODE_METADATA = 1
        private const val CODE_METADATA_ONE = 2
        private const val CODE_STICKERS = 3
        private const val CODE_STICKER_ASSET = 4

        const val COL_PACK_IDENTIFIER = "sticker_pack_identifier"
        const val COL_PACK_NAME = "sticker_pack_name"
        const val COL_PACK_PUBLISHER = "sticker_pack_publisher"
        const val COL_PACK_ICON = "sticker_pack_icon"
        const val COL_ANDROID_PLAY_STORE_LINK = "android_play_store_link"
        const val COL_IOS_APP_DOWNLOAD_LINK = "ios_app_download_link"
        const val COL_PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val COL_PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val COL_PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val COL_LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val COL_IMAGE_DATA_VERSION = "image_data_version"
        const val COL_AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val COL_ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val COL_STICKER_FILE_NAME = "sticker_file_name"
        const val COL_STICKER_EMOJI = "sticker_emoji"
        const val COL_STICKER_ACCESSIBILITY_TEXT = "sticker_accessibility_text"
        const val COL_STICKER_SOUND_FILE_NAME = "sticker_sound_file_name"

        val METADATA_COLUMNS = arrayOf(
            COL_PACK_IDENTIFIER,
            COL_PACK_NAME,
            COL_PACK_PUBLISHER,
            COL_PACK_ICON,
            COL_ANDROID_PLAY_STORE_LINK,
            COL_IOS_APP_DOWNLOAD_LINK,
            COL_PUBLISHER_EMAIL,
            COL_PUBLISHER_WEBSITE,
            COL_PRIVACY_POLICY_WEBSITE,
            COL_LICENSE_AGREEMENT_WEBSITE,
            COL_IMAGE_DATA_VERSION,
            COL_AVOID_CACHE,
            COL_ANIMATED_STICKER_PACK
        )

        val STICKER_COLUMNS = arrayOf(
            COL_STICKER_FILE_NAME,
            COL_STICKER_EMOJI,
            COL_STICKER_ACCESSIBILITY_TEXT,
            COL_STICKER_SOUND_FILE_NAME
        )
    }
}