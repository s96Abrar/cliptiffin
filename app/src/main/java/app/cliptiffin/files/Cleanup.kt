package app.cliptiffin.files

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.Clock
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SettingsRepository
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first

/** The rule "7 days after watching": switching it on and off, and what happens once a day (TRD section 9B). */
class Cleanup(
    private val media: MediaRepository,
    private val settings: SettingsRepository,
    private val clock: Clock,
    private val daily: DailyCleanup,
) {
    /** What the rule would remove at once if it also counted what was watched before today. Asked before it is switched on. */
    suspend fun alreadyQualify(): List<StoredFile> =
        CleanupPolicy.removable(media.cleanupCandidates(), CleanupRule.DAYS_7, enabledAt = 0, now = clock.now())

    /** [alsoOlder]: "Remove them too". Else only what is watched from now on counts. */
    suspend fun switchOn(alsoOlder: Boolean) {
        val now = clock.now()
        settings.update {
            it.copy(cleanupRule = CleanupRule.DAYS_7, cleanupEnabledAt = if (alsoOlder) 0 else now, cleanupLastRunAt = now, cleanupOffered = true)
        }
        daily.start()
    }

    suspend fun switchOff() {
        settings.update { it.copy(cleanupRule = CleanupRule.OFF) }
        daily.stop()
    }

    /** One run. Can be stopped at any moment and run again. A file that can't be deleted comes back and is tried again tomorrow. */
    suspend fun run() {
        val saved = settings.settings.first()
        if (saved.cleanupRule == CleanupRule.OFF) return daily.stop()
        val now = clock.now()
        // The phone is full: that is when this run is needed most, so it goes on.
        val noted = note(now)
        if (!CleanupPolicy.clockIsSteady(saved.cleanupLastRunAt, now)) return
        media.removeForGood { CleanupPolicy.removable(it, saved.cleanupRule, saved.cleanupEnabledAt, now) }
        // The removal may have made room: then the date that was refused before is stored now, or the next run is not steady.
        if (!noted) note(now)
    }

    /** Stores the date of this run. False when the phone was full: the run goes on, and the date is tried again after it. */
    private suspend fun note(now: Long): Boolean = try {
        settings.update { it.copy(cleanupLastRunAt = now) }
        true
    } catch (_: IOException) {
        false
    }
}

/** Asks Android for the daily run. */
interface DailyCleanup {
    fun start()
    fun stop()
}

class WorkManagerCleanup(private val work: () -> WorkManager) : DailyCleanup {
    override fun start() {
        // The first run comes a day later, so nothing disappears in the minute the rule is switched on.
        val request = PeriodicWorkRequest.Builder(CleanupWorker::class.java, 1, TimeUnit.DAYS).setInitialDelay(1, TimeUnit.DAYS).build()
        work().enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    override fun stop() {
        work().cancelUniqueWork(NAME)
    }

    companion object {
        const val NAME = "cleanup"
    }
}

/** Exists only while the rule is on. Always answers success: the next day's run does what this one couldn't. */
class CleanupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        try {
            (applicationContext as ClipTiffinApp).container.cleanup.run()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
        } catch (_: Exception) {
            // WorkManager would write it to the log.
        }
        return Result.success()
    }
}
