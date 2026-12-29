package app.cliptiffin.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.core.graphics.get
import androidx.core.graphics.scale
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.link.await
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** A stored picture. [path] is relative to filesDir, as in `clip.thumb_path`. */
data class Thumbnail(val path: String, val width: Int, val height: Int, val averageColor: Int)

/**
 * Fetches a clip's picture and keeps a small copy. TRD section 6.5.
 * The address comes from a web site, so it is checked, and the bytes are decoded small.
 */
class Thumbnails(context: Context, client: OkHttpClient, private val dispatchers: AppDispatchers) {
    private val files: File = context.applicationContext.filesDir

    private val http = client.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .cookieJar(CookieJar.NO_COOKIES)
        .cache(null)
        .callTimeout(SECONDS, TimeUnit.SECONDS)
        .build()

    /** The first of [addresses] that gives a picture, or null. Never throws for a bad address, answer or picture. */
    suspend fun fetch(clipId: Long, addresses: List<String>): Thumbnail? = withContext(dispatchers.io) {
        addresses.firstNotNullOfOrNull { address ->
            try {
                download(address)?.let { store(clipId, it) }
            } catch (_: IOException) {
                null
            }
        }
    }

    /** For a picture that was replaced, or whose clip is gone. */
    suspend fun delete(path: String) {
        withContext(dispatchers.io) { File(files, path).takeIf { it.parentFile == File(files, FOLDER) }?.delete() }
    }

    private suspend fun download(address: String): ByteArray? {
        var url = address.toHttpUrlOrNull() ?: return null
        repeat(MOST_REQUESTS) {
            if (!mayFetch(url)) return null
            http.newCall(Request.Builder().url(url).build()).await().use { response ->
                if (response.code in REDIRECTS) {
                    url = response.header("Location")?.let(url::resolve) ?: return null
                } else {
                    if (response.code != 200 || response.body.contentLength() > MOST_BYTES) return null
                    val source = response.body.source()
                    // The length may be missing or wrong, so the bytes are counted too.
                    if (source.request(MOST_BYTES + 1)) return null
                    return source.buffer.readByteArray()
                }
            }
        }
        return null
    }

    private fun store(clipId: Long, bytes: ByteArray): Thumbnail? {
        val picture = decode(bytes) ?: return null
        val folder = File(files, FOLDER).apply { mkdirs() }
        // Another picture gets another name, so a screen that shows the old one notices.
        val name = "$clipId-${fingerprint(bytes)}.jpg"
        val unfinished = File(folder, "$name.tmp")
        try {
            unfinished.outputStream().use { if (!picture.compress(Bitmap.CompressFormat.JPEG, QUALITY, it)) return null }
            if (!unfinished.renameTo(File(folder, name))) return null
        } finally {
            unfinished.delete()
        }
        return Thumbnail("$FOLDER/$name", picture.width, picture.height, averageColor(picture))
    }

    /** Reads only the size first: a small file can claim to be a picture of a gigapixel. */
    private fun decode(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        val longer = max(size.outWidth, size.outHeight)
        if (size.outWidth <= 0 || size.outHeight <= 0 || longer > LARGEST_SOURCE) return null
        var sample = 1
        while (longer / (sample * 2) >= LONGER_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val factor = LONGER_SIDE.toFloat() / max(decoded.width, decoded.height)
        if (factor >= 1) return decoded
        return decoded.scale(max(1, (decoded.width * factor).roundToInt()), max(1, (decoded.height * factor).roundToInt()))
    }

    /** Halving again and again mixes every pixel. Scaling to 1 × 1 in one go would only look at a few in the middle. */
    private fun averageColor(picture: Bitmap): Int {
        var small = picture
        while (small.width > 1 || small.height > 1) small = small.scale(max(1, small.width / 2), max(1, small.height / 2))
        val color = small[0, 0]
        return Color.rgb(Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun fingerprint(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).take(4).joinToString("") { "%02x".format(it) }

    companion object {
        private const val FOLDER = "thumbs"
        private const val SECONDS = 20L
        private const val MOST_REQUESTS = 3
        private const val MOST_BYTES = 5_000_000L
        private const val LONGER_SIDE = 1_280
        private const val LARGEST_SOURCE = 20_000
        private const val QUALITY = 85
        private val REDIRECTS = setOf(301, 302, 303, 307, 308)

        internal fun mayFetch(url: HttpUrl): Boolean =
            url.isHttps && url.port == 443 && url.username.isEmpty() && url.password.isEmpty() &&
                (url.host == "i.ytimg.com" || url.host.endsWith(".ytimg.com") || url.host.endsWith(".fbcdn.net"))
    }
}
