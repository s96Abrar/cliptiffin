package app.cliptiffin.jobs

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.data.DetailsScheduler
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Gets titles and pictures as soon as there is a network. No notification: it takes seconds. TRD section 7.6. */
class DetailsWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as ClipTiffinApp).container
        try {
            if (container.detailsRunner.run()) container.workDetails.scheduleAgain()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // WorkManager would write an exception to the log, and its text could hold a link.
        }
        return Result.success()
    }
}

/** Queues [DetailsWorker]. Building the work and WorkManager's own start-up stay off the caller's thread. */
class WorkDetailsScheduler(private val work: () -> WorkManager, private val scope: CoroutineScope) : DetailsScheduler {

    override fun schedule() {
        // APPEND: a run that is under way may have read its list before this clip was in it.
        scope.launch { work().enqueueUniqueWork(NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request(0)) }
    }

    /**
     * After a failure. Its own name, so a new clip never waits behind a pause; the runner itself lets only one
     * run at a time. At most twice in a row, because the third failure ends the tries.
     */
    fun scheduleAgain() {
        scope.launch { work().enqueueUniqueWork(AGAIN, ExistingWorkPolicy.REPLACE, request(AGAIN_AFTER_SECONDS)) }
    }

    private fun request(delaySeconds: Long) = OneTimeWorkRequestBuilder<DetailsWorker>()
        .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
        .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
        .build()

    companion object {
        const val NOW = "details"
        const val AGAIN = "details-again"
        private const val AGAIN_AFTER_SECONDS = 60L
    }
}
