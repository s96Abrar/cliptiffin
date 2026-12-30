package app.cliptiffin.files

import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import java.io.File
import java.io.FileDescriptor
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.withContext

/**
 * Files only this app can see: `file://` addresses in filesDir/media. An unfinished one has an empty `<name>.pending` beside it.
 * [delete] also takes the short names in file_trash: `thumbs/12.jpg` (in filesDir) and `export/12` (in cacheDir).
 */
class PrivateTarget(context: Context, private val dispatchers: AppDispatchers) : MediaTarget {
    private val files: File = context.applicationContext.filesDir
    private val cache: File = context.applicationContext.cacheDir
    private val media = File(files, "media")

    override suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String = withContext(dispatchers.io) {
        media.mkdirs()
        val dot = fileName.lastIndexOf('.').takeIf { it > 0 } ?: fileName.length
        val names = sequenceOf(fileName) + generateSequence(1) { it + 1 }.map { fileName.substring(0, dot) + " ($it)" + fileName.substring(dot) }
        val file = names.map { File(media, it) }.first { it.createNewFile() }
        mark(file).createNewFile()
        Uri.fromFile(file).toString()
    }

    override suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T = withContext(dispatchers.io) {
        RandomAccessFile(existing(uri), "rw").use { block(it.fd) }
    }

    override suspend fun <T> read(uri: String, block: suspend (FileDescriptor) -> T): T? = withContext(dispatchers.io) {
        val file = try {
            existing(uri).inputStream()
        } catch (_: FileNotFoundException) {
            null
        }
        file?.use { block(it.fd) }
    }

    override suspend fun finish(uri: String): Long = withContext(dispatchers.io) {
        val file = existing(uri)
        mark(file).delete()
        file.length()
    }

    override suspend fun delete(uri: String): Boolean = withContext(dispatchers.io) {
        val file = fileOf(uri) ?: return@withContext true    // nothing of ours: never touch it, and forget it
        mark(file).delete()
        file.deleteRecursively()
    }

    override suspend fun exists(uri: String): Boolean = withContext(dispatchers.io) { fileOf(uri)?.isFile == true }

    override suspend fun pendingUris(): List<String> = withContext(dispatchers.io) {
        media.listFiles { file -> file.name.endsWith(PENDING) }.orEmpty()
            .map { Uri.fromFile(File(media, it.name.removeSuffix(PENDING))).toString() }
    }

    override suspend fun allUris(): List<String> = withContext(dispatchers.io) {
        media.listFiles { file -> !file.name.endsWith(PENDING) }.orEmpty().map { Uri.fromFile(it).toString() }
    }

    private fun mark(file: File) = File(file.path + PENDING)

    private fun existing(uri: String): File = fileOf(uri)?.takeIf { it.isFile } ?: throw FileNotFoundException()

    /** Null for anything outside the app's three folders, `..` and links included. */
    private fun fileOf(uri: String): File? {
        val (folder, file) = when {
            uri.startsWith("file:") -> media to File(uri.toUri().path ?: return null)
            uri.startsWith("thumbs/") -> File(files, "thumbs") to File(files, uri)
            uri.startsWith("export/") -> File(cache, "export") to File(cache, uri)
            else -> return null
        }
        return try {
            file.canonicalFile.takeIf { it.path.startsWith(folder.canonicalPath + File.separator) }
        } catch (_: IOException) {
            null
        }
    }

    private companion object {
        const val PENDING = ".pending"
    }
}
