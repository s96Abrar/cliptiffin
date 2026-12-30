package app.cliptiffin.files

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.core.net.toUri
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.withContext

/** Movies/ClipTiffin and Music/ClipTiffin. Needs no permission: from Android 10 an app may write and delete its own items. */
class GalleryTarget(context: Context, private val dispatchers: AppDispatchers) : MediaTarget {
    private val resolver: ContentResolver = context.applicationContext.contentResolver
    private val videos = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    private val sounds = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String = withContext(dispatchers.io) {
        val folder = if (kind == MediaKind.VIDEO) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_MUSIC
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/ClipTiffin")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(if (kind == MediaKind.VIDEO) videos else sounds, values)
        uri?.toString() ?: throw IOException("The gallery made no item")
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T = withContext(dispatchers.io) {
        val file = resolver.openFileDescriptor(uri.toUri(), "rw") ?: throw FileNotFoundException()
        file.use { block(it.fileDescriptor) }
    }

    override suspend fun <T> read(uri: String, block: suspend (FileDescriptor) -> T): T? = withContext(dispatchers.io) {
        val file = try {
            resolver.openFileDescriptor(uri.toUri(), "r")
        } catch (_: FileNotFoundException) {
            null
        } catch (_: SecurityException) {
            null                                                        // left by an earlier installation of the app
        }
        file?.use { block(it.fileDescriptor) }
    }

    override suspend fun finish(uri: String): Long = withContext(dispatchers.io) {
        val item = uri.toUri()
        val size = resolver.openFileDescriptor(item, "r")?.use { it.statSize } ?: throw FileNotFoundException()
        val changed = resolver.update(item, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        if (changed == 0) throw FileNotFoundException()
        size
    }

    /**
     * SecurityException has two reasons: the item is gone already, which is as good as deleted, or it belongs to an
     * earlier installation of the app and can't be deleted without asking. Opening it tells which.
     */
    override suspend fun delete(uri: String): Boolean = withContext(dispatchers.io) {
        try {
            resolver.delete(uri.toUri(), null, null) > 0 || !isThere(uri)
        } catch (_: SecurityException) {
            !isThere(uri)
        }
    }

    override suspend fun exists(uri: String): Boolean = withContext(dispatchers.io) { isThere(uri) }

    /** Opening tells the truth also when another app removed the file and left the gallery's row. */
    private fun isThere(uri: String): Boolean = try {
        resolver.openFileDescriptor(uri.toUri(), "r")?.use { true } ?: false
    } catch (_: FileNotFoundException) {
        false
    } catch (_: SecurityException) {
        true
    }

    override suspend fun pendingUris(): List<String> = withContext(dispatchers.io) {
        listOf(videos, sounds).flatMap { itemsIn(it, "${MediaStore.MediaColumns.IS_PENDING} = 1 AND $OUR_FOLDERS") }
    }

    /**
     * Without a permission Android shows an app only its own items. So files of an earlier installation, which belong to nobody
     * now, are neither found nor deleted: the owner removes them in the gallery.
     */
    override suspend fun allUris(): List<String> = withContext(dispatchers.io) { listOf(videos, sounds).flatMap { itemsIn(it, OUR_FOLDERS) } }

    /** Unfinished ones too, which Android leaves out by itself. */
    @Suppress("DEPRECATION") // setIncludePending is the only way on Android 10
    private fun itemsIn(collection: Uri, own: String): List<String> {
        val from = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) collection else MediaStore.setIncludePending(collection)
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, own)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
        }
        return resolver.query(from, arrayOf(MediaStore.MediaColumns._ID), query, null)?.use { rows ->
            buildList { while (rows.moveToNext()) add(Uri.withAppendedPath(collection, rows.getLong(0).toString()).toString()) }
        }.orEmpty()
    }

    private companion object {
        const val OUR_FOLDERS = "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE '%/ClipTiffin/'"
    }
}
