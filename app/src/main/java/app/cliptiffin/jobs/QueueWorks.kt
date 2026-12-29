package app.cliptiffin.jobs

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.Clock
import app.cliptiffin.core.NetworkState
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.db.JobDao
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.LONGEST_PAUSE_MS
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/** Asks Android for the time and the network that waiting jobs need. */
interface QueueWorks {
    suspend fun schedule()
    /** Asks for [schedule] in a minute, when anything waits. */
    suspend fun askLater()
}

/** What waiting jobs need. [wakeInMs] is null when none pauses. */
internal data class QueuePlan(val anyNetwork: Boolean, val wifi: Boolean, val wakeInMs: Long?)

internal fun planFor(queued: List<JobEntity>, now: Long, wifiOnly: Boolean): QueuePlan {
    // Later than any pause can be: the clock was set back. The same rule as in JobDao.
    val (due, paused) = queued.partition { it.notBefore <= now || it.notBefore > now + LONGEST_PAUSE_MS }
    val (any, wifi) = due.partition { it.fits(NetworkState.METERED, wifiOnly) }
    return QueuePlan(any.isNotEmpty(), wifi.isNotEmpty(), paused.minOfOrNull { it.notBefore - now })
}

/**
 * The only code that enqueues queue work (TRD section 7.1). Two names, because in one chain a job that may use mobile
 * data would wait behind a video that waits for Wi-Fi.
 */
class WorkManagerQueue(
    private val jobs: JobDao,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val work: () -> WorkManager,
) : QueueWorks {

    override suspend fun schedule() {
        val plan = planFor(jobs.queued(), clock.now(), settings.settings.first().wifiOnly)
        if (plan.anyNetwork) enqueue(ANY_NETWORK, NetworkType.CONNECTED)
        if (plan.wifi) enqueue(WIFI, NetworkType.UNMETERED)
        // Also beside the others: they may wait for Wi-Fi for days.
        plan.wakeInMs?.let(::wake)
    }

    override suspend fun askLater() {
        if (jobs.queued().isNotEmpty()) wake(ASK_AGAIN_MS)
    }

    private suspend fun enqueue(name: String, need: NetworkType) {
        val manager = work()
        // Work that hasn't started yet reads the list when it does. Only a run that is under way may be past that.
        val isWaiting = manager.getWorkInfosForUniqueWorkFlow(name).first().any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
        if (!isWaiting) manager.enqueueUniqueWork(name, ExistingWorkPolicy.APPEND_OR_REPLACE, request<QueueWorker>(Constraints(requiredNetworkType = need)))
    }

    private fun wake(delayMs: Long) {
        work().enqueueUniqueWork(WAKE, ExistingWorkPolicy.REPLACE, request<QueueWakeWorker>(Constraints.NONE, delayMs))
    }

    private inline fun <reified W : ListenableWorker> request(constraints: Constraints, delayMs: Long = 0) = OneTimeWorkRequest.Builder(W::class.java)
        .setConstraints(constraints)
        .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
        // WorkManager also "backs off" work that Android stopped, by default for hours after some lost connections.
        .setBackoffCriteria(BackoffPolicy.LINEAR, BACKOFF_SECONDS, TimeUnit.SECONDS)
        .build()

    companion object {
        const val ANY_NETWORK = "queue"
        const val WIFI = "queue-wifi"
        const val WAKE = "queue-wake"
        private const val BACKOFF_SECONDS = 10L
        private const val ASK_AGAIN_MS = 60_000L
    }
}

/** A pause is over. No constraint and no notification: it only plans the real work. */
class QueueWakeWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            (applicationContext as ClipTiffinApp).container.downloadQueue.schedule()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (_: Exception) {
            // WorkManager would write it to the log.
        }
        return Result.success()
    }
}
