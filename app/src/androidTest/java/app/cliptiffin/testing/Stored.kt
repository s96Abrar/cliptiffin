package app.cliptiffin.testing

import android.system.Os
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.link.BasicDetails
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A saved clip with [bytes] stored for it, as a finished download leaves it. Returns the clip's id. */
suspend fun CleanApp.stored(bytes: ByteArray, kind: MediaKind = MediaKind.VIDEO, inGallery: Boolean = false, key: String = "aaaaaaaaaaa", title: String = "Test picture"): Long {
    val container = app.container
    val target = if (inGallery) container.gallery else container.privateFiles
    val clip = (container.clipRepository.save("https://youtu.be/$key") as SaveResult.Saved).clipId
    container.clipRepository.applyBasic(clip, BasicDetails(title, "Author", null))
    val mime = if (kind == MediaKind.VIDEO) "video/mp4" else "audio/mp4"
    val uri = target.createPending(kind, "$title $key.${if (kind == MediaKind.VIDEO) "mp4" else "m4a"}", mime)
    target.write(uri) { fd ->
        var sent = 0
        while (sent < bytes.size) sent += Os.write(fd, bytes, sent, bytes.size - sent)
    }
    val size = target.finish(uri)
    container.database.media().insert(MediaFileEntity(clipId = clip, kind = kind, uri = uri, inGallery = inGallery, mime = mime, sizeBytes = size, lastUsedAt = 0, createdAt = 0))
    return clip
}

fun CleanApp.sampleBytes(name: String): ByteArray = sample(name, File(app.cacheDir, name)).run { readBytes().also { delete() } }

/** For what happens in real time, on other threads. */
suspend fun <T : Any> CleanApp.until(what: String, find: suspend () -> T?): T = withContext(app.container.dispatchers.io) {
    repeat(300) { find()?.let { return@withContext it } ?: delay(100) }
    error("Never: $what")
}
