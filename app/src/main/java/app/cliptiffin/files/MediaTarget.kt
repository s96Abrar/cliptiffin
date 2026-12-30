package app.cliptiffin.files

import app.cliptiffin.core.MediaKind
import java.io.FileDescriptor

/** Where finished media goes: the gallery, or the app's own folders (TRD section 5). */
interface MediaTarget {
    suspend fun createPending(kind: MediaKind, fileName: String, mime: String): String
    suspend fun <T> write(uri: String, block: suspend (FileDescriptor) -> T): T
    /** For reading only. Null when the file is gone. */
    suspend fun <T> read(uri: String, block: suspend (FileDescriptor) -> T): T?
    /** Makes it visible, returns the size in bytes. */
    suspend fun finish(uri: String): Long
    /** True also when it is already gone. */
    suspend fun delete(uri: String): Boolean
    suspend fun exists(uri: String): Boolean
    suspend fun pendingUris(): List<String>
    /** Everything of the app that is there, finished or not, also what no row knows. For "Delete everything". */
    suspend fun allUris(): List<String>
}
