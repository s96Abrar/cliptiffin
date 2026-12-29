package app.cliptiffin.jobs

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.JobState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Runs the queue (TRD section 7.2). Always answers success: a failure would end the runs that wait behind it, and a retry
 * would hold them up. What is left to do is in the database.
 */
class QueueWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    private val container get() = (applicationContext as ClipTiffinApp).container

    override suspend fun doWork(): Result {
        try {
            coroutineScope {
                var notification: Job? = null
                container.downloadQueue.work { notification = launch { goToForeground() } }
                notification?.cancelAndJoin()
            }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()                    // Android stopped it. Else it came from inside
        } catch (_: Exception) {
            // WorkManager would write an exception to the log, and its text could hold a link.
        } finally {
            // A last update may have come after WorkManager removed it. Android ignores this while the service runs.
            withContext(NonCancellable) { container.queueNotifier.clearProgress() }
        }
        return Result.success()
    }

    /**
     * From Android 12 an app may only do this while it is on the screen. A refused try is worse than none: WorkManager then
     * takes the work for a foreground one and no longer stops it when Android asks for that. So it waits for the screen, and
     * goes on as ordinary work until then; Android gives that ten minutes at a time.
     */
    private suspend fun CoroutineScope.goToForeground() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) container.isInFront.first { it }
        val notifier = container.queueNotifier
        try {
            setForeground(notifier.foregroundInfo(null, null, 0))
        } catch (e: CancellationException) {
            throw e                                                     // it is an IllegalStateException too
        } catch (_: IllegalStateException) {
            return
        }
        combine(container.jobRepository.observe(), container.jobRunner.progress) { items, progress ->
            val running = items.firstOrNull { it.state == JobState.RUNNING }
            Triple(running, running?.let { progress[it.jobId]?.percent }, items.count { it.state == JobState.QUEUED })
        }.conflate().collect { (running, percent, waiting) ->
            notifier.progress(running, percent, waiting)
            delay(UPDATE_EVERY_MS)                                      // Android drops notifications that come too fast
        }
    }

    private companion object {
        const val UPDATE_EVERY_MS = 1_000L
    }
}
