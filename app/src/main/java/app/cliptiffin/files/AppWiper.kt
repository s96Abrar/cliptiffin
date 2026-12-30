package app.cliptiffin.files

import app.cliptiffin.data.MediaRepository
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.QueueStopper
import app.cliptiffin.transcript.ServiceKeyStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

sealed interface WipeResult {
    /** Nothing but files was deleted, and these are still there. The library lists them again. */
    data class FilesRemain(val uris: List<String>) : WipeResult
    /** Android is ending the app. Nobody may see this one for long. */
    data object Closing : WipeResult
    /** Android refused to clear the app's storage. */
    data object Refused : WipeResult
}

/**
 * "Delete everything" (TRD section 11.2). What lies outside the app's own storage goes first, one file at a time, because
 * afterwards nothing would know about it. Then Android empties the app's storage as a whole and ends the app, so there is no
 * list of tables, folders and settings that could have a gap.
 *
 * Stopped half-way, the library has what is left. It doesn't go on by itself at the next start: nothing is deleted without a tap.
 */
class AppWiper(
    private val queue: QueueStopper,
    private val jobs: JobRepository,
    private val media: MediaRepository,
    private val keys: ServiceKeyStore,
    /** Planned background work and notifications: neither may outlive the library. */
    private val forgetPlans: () -> Unit,
    /** `ActivityManager.clearApplicationUserData()`. False when Android refuses. */
    private val clearData: () -> Boolean,
) {
    suspend fun deleteEverything(evenIfFilesRemain: Boolean): WipeResult = queue.whileStopped {
        // On a full phone this can't be written. The queue stands still all the same.
        attempt { jobs.cancelAll() }
        attempt { queue.removeLeftovers() }                             // they can be the largest of all, should a file remain
        val left = media.deleteAll()
        if (left.isNotEmpty() && !evenIfFilesRemain) return@whileStopped WipeResult.FilesRemain(left)
        // Android removes both together with the app's storage. The key doesn't wait for that.
        attempt { keys.clear() }
        attempt { forgetPlans() }
        if (clearData()) WipeResult.Closing else WipeResult.Refused
    }

    private suspend fun attempt(step: suspend () -> Unit) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
        }
    }
}
