package app.cliptiffin.share

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import androidx.core.net.toFile
import androidx.core.net.toUri
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.oneLine
import kotlinx.coroutines.withContext

enum class ShareKind { LINK, VIDEO, AUDIO, TEXT }

/** An installed app with a button of its own on the share sheet. */
data class ShareTarget(val packageName: String, val label: String)

/** From more than this, S-11 says that WhatsApp may refuse a video. Nobody has measured it yet: TC-LIVE-3 does. */
const val LARGE_VIDEO_BYTES = 100_000_000L

/**
 * Hands one thing to another app: a link, or one file that only the chosen app may read. TRD section 10.
 * Text joins in phase 8; until then [ShareKind.TEXT] is an error, and no screen offers it.
 */
class ShareOut(context: Context, private val media: MediaRepository, private val dispatchers: AppDispatchers) {
    private val context: Context = context.applicationContext
    private val packages: PackageManager = context.packageManager

    /** Asks Android, so not from the main thread. */
    fun targets(kind: ShareKind): List<ShareTarget> = listOf(WHATSAPP, WHATSAPP_BUSINESS, FACEBOOK).mapNotNull { name ->
        when {
            name == FACEBOOK && kind == ShareKind.TEXT -> null          // it throws a text away
            !takes(Intent(Intent.ACTION_SEND).setType(typeOf(kind)).setPackage(name)) -> null
            else -> ShareTarget(name, labelOf(name))
        }
    }

    /** The app's own picture, [size] pixels wide, or null when it has gone meanwhile. */
    suspend fun icon(target: ShareTarget, size: Int): Bitmap? = withContext(dispatchers.io) {
        try {
            packages.getApplicationIcon(target.packageName).toBitmap(size, size)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    /**
     * What to start. A [target] that is null, or no longer there, gives the phone's own menu. An error means that the file
     * is gone: call [MediaRepository.dropMissing] and offer to get it again.
     */
    suspend fun intent(clip: ClipView, kind: ShareKind, target: ShareTarget?): Outcome<Intent> = withContext(dispatchers.io) {
        val send = when (kind) {
            ShareKind.LINK -> link(clip)
            ShareKind.VIDEO -> file(clip.video)
            ShareKind.AUDIO -> file(clip.audio)
            ShareKind.TEXT -> null
        } ?: return@withContext Outcome.Err(AppError(ErrorCode.UNKNOWN))
        val own = target?.let { Intent(send).setPackage(it.packageName) }
        Outcome.Ok(if (own != null && takes(own)) own else menu(send))
    }

    /** Always the tidied address: the shared one can carry marks that say who shared it. */
    private fun link(clip: ClipView) = Intent(Intent.ACTION_SEND).setType(TEXT)
        .putExtra(Intent.EXTRA_TEXT, listOfNotNull(clip.row.title?.let { oneLine(it).trim().ifEmpty { null } }, clip.canonicalUrl).joinToString("\n"))

    private suspend fun file(file: MediaFileEntity?): Intent? {
        val address = file?.let { addressToRead(it) } ?: return null
        media.touch(file.id)
        return Intent(Intent.ACTION_SEND)
            .setType(typeOf(if (file.kind == MediaKind.VIDEO) ShareKind.VIDEO else ShareKind.AUDIO))
            .putExtra(Intent.EXTRA_STREAM, address)
            // Android gives the permission to what is in the ClipData: this one address.
            .apply { clipData = ClipData.newRawUri(null, address) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** The address another app can read [file] under, or null when the file is gone. [OpenFile] hands out the same. */
    internal suspend fun addressToRead(file: MediaFileEntity): Uri? = withContext(dispatchers.io) {
        if (media.isThere(file)) addressOf(file) else null
    }

    /** A gallery item has an address that others can use. A private file gets one from the FileProvider. */
    private fun addressOf(file: MediaFileEntity): Uri? {
        val uri = file.uri.toUri()
        if (uri.scheme != "file") return uri
        return try {
            FileProvider.getUriForFile(context, authority(context), uri.toFile())
        } catch (_: IllegalArgumentException) {
            null                                                        // outside the two folders
        }
    }

    private fun menu(send: Intent): Intent = Intent.createChooser(send, null)
        // Sharing a link with this app itself would only save it again.
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, ShareReceiverActivity::class.java)))

    private fun takes(intent: Intent) = packages.resolveActivity(intent, 0) != null

    private fun labelOf(name: String): String = when (name) {
        WHATSAPP -> context.getString(R.string.share_whatsapp)
        FACEBOOK -> context.getString(R.string.share_facebook)
        else -> try {
            packages.getApplicationLabel(packages.getApplicationInfo(name, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            context.getString(R.string.share_whatsapp)
        }
    }

    private fun typeOf(kind: ShareKind) = when (kind) {
        ShareKind.LINK, ShareKind.TEXT -> TEXT
        ShareKind.VIDEO -> "video/mp4"
        ShareKind.AUDIO -> "audio/mp4"
    }

    companion object {
        private const val TEXT = "text/plain"
        private const val WHATSAPP = "com.whatsapp"
        private const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
        private const val FACEBOOK = "com.facebook.katana"

        /** The same words as in the manifest. */
        fun authority(context: Context) = "${context.packageName}.files"
    }
}
