package app.cliptiffin.data

import app.cliptiffin.core.Clock
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    /** Work folders of the jobs that went with the clips. */
    private val afterwards: suspend () -> Unit = {},
) {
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

    private suspend fun remove() {
        val now = clock.now()
        clips.purgeDeleted(now)
        media.purgeRemoved(now)
        media.emptyTrash()
        afterwards()
    }

    private companion object {
        const val MARGIN_MS = 1_000L
    }
}
