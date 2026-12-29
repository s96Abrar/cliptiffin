package app.cliptiffin.files

import androidx.room.withTransaction
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.replaceMedia
import app.cliptiffin.engine.DownloadedMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

data class StoredMedia(val uri: String, val mime: String, val sizeBytes: Long, val height: Int?, val durationMs: Long?)

/**
 * Turns what the engine left in the work folder into one finished file and one row, or into nothing (TRD section 8.6).
 * The order of the steps is what makes a kill at any moment safe: StartupRecovery finds a file either without a job, or
 * under `job.output_uri`, or finished.
 */
class MediaPublisher(
    private val db: ClipTiffinDatabase,
    private val joiner: MediaJoiner,
    private val gallery: MediaTarget,
    private val privateFiles: MediaTarget,
    private val freeSpace: FreeSpace,
    private val clock: Clock,
) {
    /** `CANCELLED` when the job was cancelled or its clip deleted meanwhile. Then nothing is left either. */
    suspend fun publish(jobId: Long, clipId: Long, kind: MediaKind, media: DownloadedMedia, inGallery: Boolean): Outcome<StoredMedia> {
        val clip = db.clips().byId(clipId) ?: return cancelled()
        val isVideo = kind == MediaKind.VIDEO
        val mime = if (isVideo) "video/mp4" else "audio/mp4"
        val name = FileNames.forMedia(clip.title ?: clip.sharedTitle, clip.mediaKey.substringAfter(':'), if (isVideo) "mp4" else "m4a")
        val target = if (inGallery) gallery else privateFiles

        var uri: String? = null
        var done = false
        try {
            // Not cancellable in between, or nobody would know the new item until the next start.
            withContext(NonCancellable) { uri = target.createPending(kind, name, mime) }
            val output = uri ?: return cancelled()
            currentCoroutineContext().ensureActive()
            if (db.jobs().setOutput(jobId, output) == 0) return cancelled()
            val joined = when (val answer = target.write(output) { out -> joiner.join(media.video.takeIf { isVideo }, media.audio, out) }) {
                is Outcome.Err -> return answer
                is Outcome.Ok -> answer.value
            }
            val stored = StoredMedia(output, mime, target.finish(output), joined.height, joined.durationMs)
            withContext(NonCancellable) { done = commit(jobId, kind, stored, inGallery) }
            return if (done) Outcome.Ok(stored) else cancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The gallery and the file system throw many kinds, and their texts hold the file's name.
            currentCoroutineContext().ensureActive()
            return Outcome.Err(AppError(if (freeSpace.bytes() < NEARLY_FULL_BYTES) ErrorCode.STORAGE_FULL else ErrorCode.UNKNOWN))
        } finally {
            val left = uri
            if (left != null && !done) withContext(NonCancellable) { remove(target, jobId, left) }
        }
    }

    /** False when the job isn't running any more. The clip may have moved into another one during the download. */
    private suspend fun commit(jobId: Long, kind: MediaKind, stored: StoredMedia, inGallery: Boolean): Boolean = db.withTransaction {
        val now = clock.now()
        if (db.jobs().finish(jobId, now) == 0) return@withTransaction false
        val clipId = db.jobs().byId(jobId)?.clipId ?: return@withTransaction false
        db.replaceMedia(
            MediaFileEntity(
                clipId = clipId, kind = kind, uri = stored.uri, inGallery = inGallery, mime = stored.mime, sizeBytes = stored.sizeBytes,
                durationMs = stored.durationMs, height = stored.height, lastUsedAt = now, createdAt = now,
            ),
        )
        true
    }

    /** What can't be deleted now keeps its address in the job, and StartupRecovery tries again. */
    private suspend fun remove(target: MediaTarget, jobId: Long, uri: String) {
        val gone = try {
            target.delete(uri)
        } catch (_: Exception) {
            false
        }
        if (gone) db.jobs().clearOutput(jobId, uri)
    }

    private fun cancelled() = Outcome.Err(AppError(ErrorCode.CANCELLED))
}
