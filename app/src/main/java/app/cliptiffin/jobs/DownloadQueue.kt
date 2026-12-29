package app.cliptiffin.jobs

import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

interface QueueStopper {
    /**
     * For "Delete everything": stops what runs, and while [block] works nothing starts and nobody writes a file. A program that
     * doesn't end in time is not waited for: the app is about to end, and that ends it too.
     */
    suspend fun <T> whileStopped(block: suspend () -> T): T

    /** Half-downloaded files of jobs that no longer wait. */
    suspend fun removeLeftovers()
}

/**
 * The one queue of the app (TRD sections 7.1 and 7.2). Its lock is what keeps two downloads from running at once, whatever
 * WorkManager starts. Everything that changes a job calls [schedule] afterwards.
 */
class DownloadQueue(
    private val works: QueueWorks,
    private val network: NetworkMonitor,
    private val runner: JobRunner,
    private val recovery: suspend () -> Unit,
) : QueueScheduler, JobCanceller, QueueStopper {

    private val lock = Mutex()
    @Volatile private var recovered = false
    @Volatile private var closed = false
    @Volatile private var run: Job? = null                              // the one that holds the lock

    override suspend fun schedule() {
        works.schedule()
        runner.removeLeftovers()
    }

    override suspend fun removeLeftovers() = runner.removeLeftovers()

    override fun cancel(jobId: Long) = runner.cancel(jobId)

    /**
     * For QueueWorker. [onDue] is called when there really is something to do. It must not wait.
     *
     * When another run has the lock, this one is over at once: the other one takes every job, and asks for new work after
     * it let go of the lock, so a job that was added in its last moment isn't forgotten.
     */
    suspend fun work(onDue: () -> Unit) {
        // WorkManager can see the network a moment before the app does.
        withTimeoutOrNull(NETWORK_MS) { network.state.first { it != NetworkState.OFFLINE } }
        if (closed || !lock.tryLock()) return
        var worked = false
        try {
            coroutineScope {
                run = coroutineContext.job
                if (closed) return@coroutineScope
                recover()
                if (runner.hasDue()) {
                    worked = true
                    onDue()
                    runner.runEligible()
                }
            }
        } finally {
            run = null
            lock.unlock()
            withContext(NonCancellable) {
                // Nothing to do although work was planned: WorkManager and the app see the network differently.
                // Asking again at once would go round in circles.
                if (worked) schedule() else works.askLater()
            }
        }
    }

    /** The app is on the screen. Cancelled when it leaves. */
    suspend fun appInFront() {
        schedule()
        if (recovered) return
        delay(AFTER_START_MS)
        if (closed || !lock.tryLock()) return                           // a worker is at it, and it does the same
        try {
            recover()
        } finally {
            lock.unlock()
            withContext(NonCancellable) { schedule() }
        }
    }

    override suspend fun <T> whileStopped(block: suspend () -> T): T {
        closed = true
        var locked = false
        try {
            run?.cancel()
            locked = withTimeoutOrNull(STOP_MS) { lock.lock(); true } ?: false
            return block()
        } finally {
            if (locked) lock.unlock()
            closed = false
        }
    }

    /** Needs the lock. */
    private suspend fun recover() {
        if (recovered) return
        recovery()
        recovered = true
    }

    private companion object {
        const val NETWORK_MS = 10_000L
        const val AFTER_START_MS = 5_000L
        const val STOP_MS = 15_000L
    }
}
