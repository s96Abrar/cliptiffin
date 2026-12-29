package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import kotlinx.coroutines.flow.Flow

data class JobWithClip(
    @Embedded val job: JobEntity,
    @ColumnInfo(name = "shown_title") val shownTitle: String?,
    @ColumnInfo(name = "clip_thumb") val thumbPath: String?,
    @ColumnInfo(name = "clip_platform") val platform: Platform,
)

/** The longest pause after a failure. A job that says it waits longer was written before the clock was set back. */
const val LONGEST_PAUSE_MS = 120_000L
/** A job that was cut off by a crash this often is given up. */
const val MAX_INTERRUPTIONS = 5

/** The job fits the network rule of TRD section 7.1. Needs :unmetered and :wifiOnly. */
private const val FITS = "(:unmetered OR NOT :wifiOnly OR allow_metered = 1 OR needs_media = 0)"
private const val DUE = "(not_before <= :now OR not_before > :now + $LONGEST_PAUSE_MS)"

@Dao
interface JobDao {
    @Insert suspend fun insert(job: JobEntity): Long

    @Query("SELECT * FROM job WHERE id = :id") suspend fun byId(id: Long): JobEntity?
    @Query("SELECT * FROM job WHERE clip_id = :clipId") suspend fun allOfClip(clipId: Long): List<JobEntity>
    @Query("SELECT * FROM job WHERE clip_id = :clipId AND type = :type") suspend fun ofType(clipId: Long, type: JobType): JobEntity?
    @Query("DELETE FROM job WHERE id = :id") suspend fun deleteNow(id: Long)
    @Query("UPDATE job SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)

    @Query(
        """SELECT j.*, COALESCE(c.title, c.shared_title) AS shown_title, c.thumb_path AS clip_thumb, c.platform AS clip_platform
           FROM job j JOIN clip c ON c.id = j.clip_id WHERE c.deleted_at IS NULL ORDER BY j.created_at, j.id""",
    )
    fun observe(): Flow<List<JobWithClip>>

    /** Asked again: as good as new, except its id. Never a job that is waiting or running. */
    @Query(
        """UPDATE job SET state = 'QUEUED', quality = :quality, then_share = :thenShare, allow_metered = 0,
             needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END, stage = NULL, attempts = 0, interruptions = 0,
             engine_retried = 0, not_before = 0, retry_at = NULL, error_code = NULL, bytes_needed = NULL, output_uri = NULL,
             created_at = :now, updated_at = :now
           WHERE id = :id AND state NOT IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun askAgain(id: Long, quality: VideoQuality?, thenShare: Boolean, now: Long): Int

    /** "Get it, then share" for a job that is on its way already. */
    @Query("UPDATE job SET then_share = 1 WHERE id = :id AND state IN ('QUEUED', 'RUNNING')")
    suspend fun alsoShare(id: Long): Int

    /** Try again: keeps the quality, "Use mobile data" and "then share". */
    @Query(
        """UPDATE job SET state = 'QUEUED', needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END,
             stage = NULL, attempts = 0, interruptions = 0, engine_retried = 0, not_before = 0, retry_at = NULL,
             error_code = NULL, bytes_needed = NULL, created_at = :now, updated_at = :now
           WHERE id = :id AND state IN ('FAILED', 'CANCELLED')
             AND EXISTS (SELECT 1 FROM clip c WHERE c.id = job.clip_id AND c.deleted_at IS NULL)""",
    )
    suspend fun retry(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'QUEUED', needs_media = CASE WHEN type = 'TRANSCRIPT' THEN 0 ELSE 1 END,
             stage = NULL, attempts = 0, interruptions = 0, engine_retried = 0, not_before = 0, retry_at = NULL,
             error_code = NULL, bytes_needed = NULL, updated_at = :now
           WHERE state = 'FAILED' AND error_code = 'EXTRACTOR_OUTDATED'
             AND EXISTS (SELECT 1 FROM clip c WHERE c.id = job.clip_id AND c.deleted_at IS NULL)""",
    )
    suspend fun requeueOutdated(now: Long): Int

    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, updated_at = :now
           WHERE id = :id AND state IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun cancel(id: Long, now: Long): Int

    /** A failed job leaves the list. Its clip then looks as if the file was never asked for. */
    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, retry_at = NULL, error_code = NULL, bytes_needed = NULL, updated_at = :now
           WHERE id = :id AND state = 'FAILED'""",
    )
    suspend fun dismiss(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, updated_at = :now
           WHERE clip_id IN (:clipIds) AND state IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun cancelOfClips(clipIds: List<Long>, now: Long): Int

    @Query("SELECT id FROM job WHERE state IN ('QUEUED', 'RUNNING')") suspend fun activeIds(): List<Long>

    @Query("UPDATE job SET allow_metered = 1, updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun useMobileData(id: Long, now: Long): Int

    // --- The queue (TRD section 7.3). A number returned as 0 means: somebody else changed the job first. ---

    @Query("SELECT * FROM job WHERE state = 'QUEUED' AND $DUE AND $FITS ORDER BY created_at, id LIMIT 1")
    suspend fun nextDue(now: Long, unmetered: Boolean, wifiOnly: Boolean): JobEntity?

    /** Follows [nextDue], for the pause after a failure. */
    @Query("SELECT COUNT(*) FROM job WHERE state = 'QUEUED' AND $DUE AND $FITS")
    fun dueCount(now: Long, unmetered: Boolean, wifiOnly: Boolean): Flow<Int>

    /** When the first pause ends, for jobs that could run on this network. */
    @Query("SELECT MIN(not_before) FROM job WHERE state = 'QUEUED' AND NOT $DUE AND $FITS")
    suspend fun nextLater(now: Long, unmetered: Boolean, wifiOnly: Boolean): Long?

    @Query("SELECT * FROM job WHERE state = 'QUEUED'") suspend fun queued(): List<JobEntity>

    /** Null once the row is gone. */
    @Query("SELECT state FROM job WHERE id = :id") fun stateOf(id: Long): Flow<JobState?>

    @Query("UPDATE job SET state = 'RUNNING', stage = 'FETCHING', updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun start(id: Long, now: Long): Int

    /** A text without captions: from now on the job follows the Wi-Fi rule. [askAgain] and [retry] take it back. */
    @Query("UPDATE job SET needs_media = 1 WHERE id = :id AND state = 'RUNNING'")
    suspend fun setNeedsMedia(id: Long): Int

    @Query("SELECT needs_media FROM job WHERE id = :id") fun needsMedia(id: Long): Flow<Boolean?>

    @Query("UPDATE job SET stage = :stage WHERE id = :id AND state = 'RUNNING'")
    suspend fun setStage(id: Long, stage: JobStage): Int

    @Query("UPDATE job SET output_uri = :uri WHERE id = :id AND state = 'RUNNING'")
    suspend fun setOutput(id: Long, uri: String): Int

    /** In any state: the file is gone. */
    @Query("UPDATE job SET output_uri = NULL WHERE id = :id AND output_uri = :uri")
    suspend fun clearOutput(id: Long, uri: String)

    @Query("UPDATE job SET engine_retried = 1 WHERE id = :id AND state = 'RUNNING' AND engine_retried = 0")
    suspend fun markEngineRetried(id: Long): Int

    /** An orderly stop. It counts as nothing. */
    @Query("UPDATE job SET state = 'QUEUED', stage = NULL, updated_at = :now WHERE id = :id AND state = 'RUNNING'")
    suspend fun requeue(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'QUEUED', stage = NULL, attempts = attempts + 1, not_before = :notBefore, updated_at = :now
           WHERE id = :id AND state = 'RUNNING'""",
    )
    suspend fun retryLater(id: Long, notBefore: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'FAILED', stage = NULL, error_code = :code, retry_at = :retryAt, bytes_needed = :bytesNeeded,
             updated_at = :now
           WHERE id = :id AND state = 'RUNNING'""",
    )
    suspend fun fail(id: Long, code: ErrorCode, retryAt: Long?, bytesNeeded: Long?, now: Long): Int

    @Query(
        """UPDATE job SET state = 'DONE', stage = NULL, output_uri = NULL, error_code = NULL, updated_at = :now
           WHERE id = :id AND state = 'RUNNING'""",
    )
    suspend fun finish(id: Long, now: Long): Int

    // --- After a crash (TRD section 7.8). Only while no job can run. ---

    @Query("SELECT id FROM job WHERE type = 'TRANSCRIPT' AND state = 'RUNNING'") suspend fun runningTranscripts(): List<Long>

    @Query("SELECT output_uri FROM job WHERE output_uri IS NOT NULL") suspend fun unfinishedOutputs(): List<String>

    @Query("UPDATE job SET output_uri = NULL WHERE output_uri IS NOT NULL") suspend fun clearOutputs()

    @Query(
        """UPDATE job SET stage = NULL, interruptions = interruptions + 1, updated_at = :now,
             state = CASE WHEN interruptions + 1 >= $MAX_INTERRUPTIONS THEN 'FAILED' ELSE 'QUEUED' END,
             error_code = CASE WHEN interruptions + 1 >= $MAX_INTERRUPTIONS THEN 'UNKNOWN' ELSE NULL END
           WHERE state = 'RUNNING'""",
    )
    suspend fun requeueInterrupted(now: Long): Int
}
