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
                val packId = uri.lastPathSegment ?: return null
                val pack = runBlocking { dao.getPackById(packId) } ?: return null
                buildPacksCursor(uri, listOf(pack))
            }
            CODE_STICKERS -> {
                val packId = uri.lastPathSegment ?: return null
                val items = runBlocking { dao.getStickersInPackOnce(packId) }
                val cursor = MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji"))
                items.forEach { item ->
                    cursor.addRow(arrayOf<Any>(item.fileName, item.emojis))
                }
                cursor.setNotificationUri(ctx.contentResolver, uri)
                cursor
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != CODE_STICKER_ASSET) return null
        val segments = uri.pathSegments
        if (segments.size < 3) throw FileNotFoundException("Invalid sticker asset URI: $uri")
        val packId = segments[1]
        val fileName = segments[2]
        val ctx = context ?: throw FileNotFoundException("Missing context")
        val file = File(File(File(ctx.filesDir, "stickers"), packId), fileName)
        if (!file.exists()) throw FileNotFoundException("Sticker asset not found: ${file.absolutePath}")
        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        return AssetFileDescriptor(pfd, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    override fun getType(uri: Uri): String? = when (matcher.match(uri)) {
        CODE_METADATA -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
        CODE_METADATA_ONE -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
        CODE_STICKERS -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
        CODE_STICKER_ASSET -> if (uri.lastPathSegment?.endsWith(".png") == true) "image/png" else "image/webp"
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    private fun buildPacksCursor(uri: Uri, packs: List<StickerPackEntity>): Cursor {
        val columns = arrayOf(
            "sticker_pack_identifier",
            "sticker_pack_name",
            "sticker_pack_publisher",
            "sticker_pack_icon",
            "android_play_store_link",
            "ios_app_download_link",
            "sticker_pack_publisher_email",
            "sticker_pack_publisher_website",
            "sticker_pack_privacy_policy_website",
            "sticker_pack_license_agreement_website",
            "image_data_version",
            "avoid_cache",
            "animated_sticker_pack"
        )
        val cursor = MatrixCursor(columns)
        packs.forEach { p ->
            cursor.addRow(
                arrayOf<Any>(
                    p.id,
                    p.name,
                    p.publisher,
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
    }
}