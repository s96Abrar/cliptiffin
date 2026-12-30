package app.cliptiffin.files

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** What became of a document the owner chose in Android's "save as". */
sealed interface Written<out T> {
    data class Complete<T>(val value: T) : Written<T>
    /** Nothing was written, and no half or empty file is left behind. */
    data object NotAtAll : Written<Nothing>
    /** Part of it is there and can't be deleted from here. The owner must hear that. */
    data object Partly : Written<Nothing>
}

/**
 * Writes a whole document or none: on a full phone half a library would look like a good copy until somebody needs it. The one
 * that was begun is deleted again. If it replaced an earlier file, that one's content was cut off already when writing began.
 * Call it on the io dispatcher. No message of the other app is shown or logged.
 */
suspend fun <T : Any> ContentResolver.writeDocument(to: Uri, write: suspend (OutputStream) -> T): Written<T> {
    var begun = false
    try {
        // "wt": cuts off what is left of a longer file that is overwritten.
        val value = openOutputStream(to, "wt")?.use { begun = true; write(it) }
        if (value != null) return Written.Complete(value)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
    }
    // Not even opened: an earlier file with something in it is still whole. The empty one the dialog just made can go.
    if (!begun && !isEmpty(to)) return Written.NotAtAll
    return if (deleted(to) || !begun) Written.NotAtAll else Written.Partly
}

private fun ContentResolver.isEmpty(document: Uri): Boolean = try {
    query(document, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { it.moveToFirst() && !it.isNull(0) && it.getLong(0) == 0L } == true
} catch (_: Exception) {
    false
}

private fun ContentResolver.deleted(document: Uri): Boolean = try {
    DocumentsContract.deleteDocument(this, document)
} catch (_: Exception) {
    false                                                               // not every place of the phone can delete
}
