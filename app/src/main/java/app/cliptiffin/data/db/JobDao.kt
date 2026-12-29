package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.JobType
import app.cliptiffin.core.VideoQuality
import kotlinx.coroutines.flow.Flow

data class JobWithClip(
    @Embedded val job: JobEntity,
    @ColumnInfo(name = "shown_title") val shownTitle: String?,
    @ColumnInfo(name = "clip_thumb") val thumbPath: String?,
)

@Dao
interface JobDao {
    @Insert suspend fun insert(job: JobEntity): Long

    @Query("SELECT * FROM job WHERE id = :id") suspend fun byId(id: Long): JobEntity?
    @Query("SELECT * FROM job WHERE clip_id = :clipId") suspend fun allOfClip(clipId: Long): List<JobEntity>
    @Query("SELECT * FROM job WHERE clip_id = :clipId AND type = :type") suspend fun ofType(clipId: Long, type: JobType): JobEntity?
    @Query("DELETE FROM job WHERE id = :id") suspend fun deleteNow(id: Long)
    @Query("UPDATE job SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)

    @Query(
        """SELECT j.*, COALESCE(c.title, c.shared_title) AS shown_title, c.thumb_path AS clip_thumb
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

    @Query(
        """UPDATE job SET state = 'CANCELLED', stage = NULL, updated_at = :now
           WHERE clip_id IN (:clipIds) AND state IN ('QUEUED', 'RUNNING')""",
    )
    suspend fun cancelOfClips(clipIds: List<Long>, now: Long): Int

    @Query("SELECT id FROM job WHERE state IN ('QUEUED', 'RUNNING')") suspend fun activeIds(): List<Long>

    @Query("UPDATE job SET allow_metered = 1, updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun useMobileData(id: Long, now: Long): Int

    // For the queue in phase 6 (TRD §7.3). They are here so that their indexes and conditions are tested with the schema.
    @Query(
        """SELECT * FROM job WHERE state = 'QUEUED' AND not_before <= :now
             AND (:unmetered OR NOT :wifiOnly OR allow_metered = 1 OR needs_media = 0)
           ORDER BY created_at, id LIMIT 1""",
    )
    suspend fun nextDue(now: Long, unmetered: Boolean, wifiOnly: Boolean): JobEntity?

    @Query("UPDATE job SET state = 'RUNNING', stage = 'FETCHING', updated_at = :now WHERE id = :id AND state = 'QUEUED'")
    suspend fun start(id: Long, now: Long): Int

    @Query(
        """UPDATE job SET state = 'DONE', stage = NULL, output_uri = NULL, error_code = NULL, updated_at = :now
           WHERE id = :id AND state = 'RUNNING'""",
    )
    suspend fun finish(id: Long, now: Long): Int
}
