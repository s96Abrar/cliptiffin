package app.cliptiffin.jobs

import androidx.room.withTransaction
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.data.db.JobWithClip
import app.cliptiffin.data.db.TrashEntity
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** One row of the download list (TRD section 5). */
data class DownloadItem(
    val jobId: Long, val clipId: Long, val clipTitle: String, val thumbPath: String?, val platform: Platform, val type: JobType,
    val state: JobState, val stage: JobStage?, val quality: VideoQuality?,
    /** Waits for Wi-Fi while "Wi-Fi only" is on. [app.cliptiffin.ui.downloads.waitingFor] knows whether it does so now. */
    val waitingForWifi: Boolean,
    val error: AppError?, val updatedAt: Long,
)

sealed interface EnqueueResult {
    data class Added(val jobId: Long) : EnqueueResult
    data class AlreadyActive(val jobId: Long) : EnqueueResult
}

/** Every change to a job is one conditional update in JobDao; the number it returns says whether anything changed. */
class JobRepository(
    private val db: ClipTiffinDatabase,
    private val scheduler: QueueScheduler,
    private val runner: JobCanceller,
    private val clock: Clock,
) {
    private val background = db.queryExecutor.asCoroutineDispatcher()

    fun observe(): Flow<List<DownloadItem>> = db.jobs().observe().map { rows -> rows.map { it.toItem() } }
        .distinctUntilChanged()
        .flowOn(background)

    suspend fun enqueue(clipId: Long, type: JobType, quality: VideoQuality? = null, thenShare: Boolean = false): EnqueueResult {
        val result = db.withTransaction { enqueueNow(clipId, type, quality, thenShare) }
        if (result is EnqueueResult.Added) scheduler.schedule()
        return result
    }

    /** Clips that already have the file, or the transcript, are skipped. The queue then uses the quality setting. */
    suspend fun enqueueAll(clipIds: List<Long>, type: JobType): Int {
        val added = db.withTransaction {
            clipIds.distinct().count { id -> !isStored(id, type) && enqueueNow(id, type, null, false) is EnqueueResult.Added }
        }
        if (added > 0) scheduler.schedule()
        return added
    }

    suspend fun cancel(jobId: Long) {
        if (db.jobs().cancel(jobId, clock.now()) == 1) {
            runner.cancel(jobId)
            scheduler.schedule()
        }
    }

    /** For a failed job only: there is nothing to stop, and nothing to schedule. */
    suspend fun dismiss(jobId: Long) {
        db.jobs().dismiss(jobId, clock.now())
    }

    suspend fun retry(jobId: Long) {
        if (db.jobs().retry(jobId, clock.now()) == 1) scheduler.schedule()
    }

    suspend fun useMobileData(jobId: Long) {
        if (db.jobs().useMobileData(jobId, clock.now()) == 1) scheduler.schedule()
    }

    suspend fun requeueOutdated(): Int {
        val changed = db.jobs().requeueOutdated(clock.now())
        if (changed > 0) scheduler.schedule()
        return changed
    }

    suspend fun cancelAll() {
        for (id in db.jobs().activeIds()) cancel(id)
    }

    private suspend fun enqueueNow(clipId: Long, type: JobType, quality: VideoQuality?, thenShare: Boolean): EnqueueResult {
        val now = clock.now()
        if (!db.clips().isThere(clipId)) return EnqueueResult.AlreadyActive(0)
        val stored = if (type == JobType.VIDEO) quality else null
        val existing = db.jobs().ofType(clipId, type) ?: run {
            val id = db.jobs().insert(
                JobEntity(
                    clipId = clipId, type = type, state = JobState.QUEUED, quality = stored,
                    needsMedia = type != JobType.TRANSCRIPT, thenShare = thenShare, createdAt = now, updatedAt = now,
                ),
            )
            return EnqueueResult.Added(id)
        }
        return if (db.jobs().askAgain(existing.id, stored, thenShare, now) == 1) {
            // The row forgets its unfinished output, so the file must go to the trash (DATA-9).
            existing.outputUri?.let { db.trash().add(listOf(TrashEntity(it, now))) }
            EnqueueResult.Added(existing.id)
        } else {
            if (thenShare) db.jobs().alsoShare(existing.id)
            EnqueueResult.AlreadyActive(existing.id)
        }
    }

    private suspend fun isStored(clipId: Long, type: JobType): Boolean = when (type) {
        JobType.VIDEO -> hasLiveFile(clipId, MediaKind.VIDEO)
        JobType.AUDIO -> hasLiveFile(clipId, MediaKind.AUDIO)
        JobType.TRANSCRIPT -> db.transcripts().idOfClip(clipId) != null
    }

    private suspend fun hasLiveFile(clipId: Long, kind: MediaKind): Boolean =
        db.media().ofKind(clipId, kind)?.takeIf { it.deletedAt == null } != null

    private fun JobWithClip.toItem() = DownloadItem(
        jobId = job.id, clipId = job.clipId, clipTitle = shownTitle.orEmpty(), thumbPath = thumbPath, platform = platform, type = job.type,
        state = job.state, stage = job.stage, quality = job.quality,
        waitingForWifi = job.state == JobState.QUEUED && job.needsMedia && !job.allowMetered,
        error = job.errorCode?.let { AppError(it, retryAtMs = job.retryAt, bytesNeeded = job.bytesNeeded) },
        updatedAt = job.updatedAt,
    )
}
