package app.cliptiffin.files

import androidx.room.withTransaction
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.data.db.UNDO_MS
import app.cliptiffin.transcript.TranscriptService
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

/**
 * Tidies up after a crash, once per process (TRD section 7.8). Call it only while holding the queue's lock: it takes every
 * unfinished output and every running job for a left-over.
 *
 * [filesDir] and [cacheDir] are the app's own folders.
 */
class StartupRecovery(
    private val db: ClipTiffinDatabase,
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val workDirs: WorkDirs,
    private val gallery: MediaTarget,
    private val privateFiles: MediaTarget,
    private val filesDir: File,
    private val cacheDir: File,
    private val dispatchers: AppDispatchers,
    private val clock: Clock,
    /** How long Undo is on the screen: longer than usual when the owner asked Android for more time to act. */
    private val undoMs: () -> Long = { UNDO_MS },
) {
    suspend fun run() = withContext(dispatchers.io) {
        val now = clock.now()
        // Before anything is written: on a full phone these files make the room for all the rest.
        attempt { media.purgeRemoved(now, undoMs()) }
        // In one step: from here on no job names an unfinished file, and the trash knows it.
        // A text that was cut off can have left the sound of the clip behind. It is never kept (TRD section 9.1).
        val texts = db.jobs().runningTranscripts()
        db.withTransaction {
            db.trash().add(db.jobs().unfinishedOutputs().map { TrashEntity(it, now) })
            db.jobs().clearOutputs()
            db.jobs().requeueInterrupted(now)
        }
        attempt { texts.forEach(::clearSound) }
        // Each on its own: a gallery that doesn't answer must not stop downloads.
        attempt {
            clips.purgeDeleted(now, undoMs())
            media.emptyTrash()
        }
        attempt { for (target in listOf(gallery, privateFiles)) target.pendingUris().forEach { target.delete(it) } }
        attempt { workDirs.clearOrphans(db.jobs().activeIds().toSet(), olderThan = Long.MAX_VALUE) }
        attempt { File(cacheDir, "export").listFiles().orEmpty().filter { it.lastModified() < now - DAY_MS }.forEach { it.deleteRecursively() } }
        attempt { removeForgottenPictures(now) }
    }

    /** All of it goes, but not the note that the sound was sent already: the job must not send it again. */
    private fun clearSound(jobId: Long) {
        val folder = workDirs.dirFor(jobId)
        if (!File(folder, TranscriptService.SENT).exists()) return workDirs.clear(jobId)
        folder.listFiles().orEmpty().filter { it.name != TranscriptService.SENT && it.name != WorkDirs.QUALITY }.forEach { it.deleteRecursively() }
    }

    /** A picture is written before its clip names it, so a young one may still be on its way. */
    private suspend fun removeForgottenPictures(now: Long) {
        val pictures = File(filesDir, "thumbs").listFiles().orEmpty().filter { it.lastModified() < now - HOUR_MS }
        if (pictures.isEmpty()) return
        val used = db.clips().allThumbPaths().toSet()
        pictures.filter { "thumbs/${it.name}" !in used }.forEach { it.delete() }
    }

    private suspend fun attempt(step: suspend () -> Unit) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The next start of the app tries again.
        }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}
