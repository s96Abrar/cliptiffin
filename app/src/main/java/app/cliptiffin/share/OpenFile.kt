package app.cliptiffin.share

import android.content.Intent
import app.cliptiffin.data.db.MediaFileEntity

/**
 * What opens a stored file in the phone's player. TRD section 10. No app is named and there is no chooser of our own, so
 * Android asks with "Always" and the owner can settle on one. The other app may read this one file; no title and no link go
 * with it.
 */
class OpenFile(private val out: ShareOut) {
    /** Null when the file is gone. */
    suspend fun intent(file: MediaFileEntity): Intent? {
        val address = out.addressToRead(file) ?: return null
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(address, file.mime)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}
