package app.cliptiffin.jobs

import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The one queue of the app (TRD sections 7.1 and 7.2). Its lock is what keeps two downloads from running at once, whatever
 * WorkManager starts. Everything that changes a job calls [schedule] afterwards.
 */
class DownloadQueue(
    private val works: QueueWorks,
    private val network: NetworkMonitor,
    private val runner: JobRunner,
    private val recovery: suspend () -> Unit,
) : QueueScheduler, JobCanceller {

    private val lock = Mutex()
    @Volatile private var recovered = false

    override suspend fun schedule() {
        works.schedule()
        runner.removeLeftovers()
    }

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
        if (!lock.tryLock()) return
        var worked = false
        try {
            recover()
            if (runner.hasDue()) {
                worked = true
                onDue()
                runner.runEligible()
            }
        } finally {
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
        if (!lock.tryLock()) return                                     // a worker is at it, and it does the same
        try {
            recover()
        } finally {
            lock.unlock()
            withContext(NonCancellable) { schedule() }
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
    }
}
