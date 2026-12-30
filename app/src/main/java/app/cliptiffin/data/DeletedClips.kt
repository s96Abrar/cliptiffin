package app.cliptiffin.data

import android.database.sqlite.SQLiteException
import app.cliptiffin.core.Clock
import app.cliptiffin.core.isNotStored
import app.cliptiffin.files.StoredFile
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Removes for good what was deleted, once nobody can undo it any more: the rows in one transaction, then the files.
 * Runs in the app's own [scope]. When Android stops the app first, [atStart] does it at the next start.
 */
class DeletedClips(
    private val clips: ClipRepository,
    private val media: MediaRepository,
    private val clock: Clock,
    private val scope: CoroutineScope,
    /** A file couldn't be deleted and no screen shows [notRemoved]. */
    private val tell: () -> Unit = {},
    /** Work folders of the jobs that went with the clips. */
    private val afterwards: suspend () -> Unit = {},
) {
    private val stuck = MutableStateFlow<Set<Long>>(emptySet())

    /** Stored files that came back because they couldn't be deleted. S-14 says so while it is open. */
    val notRemoved: StateFlow<Set<Long>> = stuck.asStateFlow()

    private val started = AtomicBoolean()
    private var waiting: Job? = null

    /** [undoMs]: how long Undo is on the screen. Every new deletion starts the wait again, so none is cut short. */
    @Synchronized
    fun removeAfter(undoMs: Long) {
        waiting?.cancel()
        waiting = scope.launch {
            delay(undoMs + MARGIN_MS)
            remove()
        }
    }

    /** Once per process. Something deleted seconds before the app was stopped is too young; it goes with the second round. */
    fun atStart(undoMs: Long) {
        if (!started.compareAndSet(false, true)) return
        scope.launch { remove() }
        removeAfter(undoMs)
    }

    /**
     * Removes the stored files that [choose] takes out of all of them, with Undo for [undoMs]. A phone so full that not even
     * that can be written down gets its room at once instead, without Undo: this is how the owner makes space.
     */
    suspend fun remove(undoMs: Long, choose: (List<StoredFile>) -> List<StoredFile>): Removed = try {
        media.remove(choose).also { if (it.mediaIds.isNotEmpty()) removeAfter(undoMs) }
    } catch (e: SQLiteException) {
        if (!e.isNotStored) throw e
        val chosen = choose(media.cleanupCandidates())
        val left = removeNow(chosen.map { it.mediaId })
        chosen.filter { it.mediaId !in left }.let { gone -> Removed(gone.map { it.mediaId }, gone.sumOf { it.sizeBytes }, canUndo = false) }
    }

    /** Without Undo, for a phone too full to remember what was hidden. Returns what couldn't be deleted. */
    suspend fun removeNow(mediaIds: Collection<Long>): Set<Long> = media.removeAtOnce(mediaIds.toList()).toSet().also(::report)

    /** The owner tapped "Try again". */
    fun tryAgain() {
        val again = stuck.value
        stuck.value = emptySet()
        scope.launch { removeNow(again) }
    }

    private suspend fun remove() {
        val now = clock.now()
        // The files first: on a full phone they make the room that everything after them needs.
        report(media.purgeRemoved(now).toSet())
        clips.purgeDeleted(now)
        media.emptyTrash()
        afterwards()
    }

    private fun report(files: Set<Long>) {
        if (files.isEmpty()) return
        stuck.value = files
        if (stuck.subscriptionCount.value == 0) tell()
    }

    private companion object {
        const val MARGIN_MS = 1_000L
    }
}
