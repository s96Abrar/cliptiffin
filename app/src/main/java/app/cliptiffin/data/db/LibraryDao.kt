package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import kotlinx.coroutines.flow.Flow

/** One library row as the database returns it. The unique indexes make sure each join finds at most one row. */
data class LibraryItem(
    val id: Long,
    val platform: Platform,
    @ColumnInfo(name = "shown_title") val shownTitle: String?,
    val author: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    @ColumnInfo(name = "thumb_path") val thumbPath: String?,
    @ColumnInfo(name = "thumb_width") val thumbWidth: Int?,
    @ColumnInfo(name = "thumb_height") val thumbHeight: Int?,
    @ColumnInfo(name = "average_color") val averageColor: Int?,
    @ColumnInfo(name = "meta_state") val metaState: MetaState,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "watch_state") val watchState: WatchState,
    @ColumnInfo(name = "position_ms") val positionMs: Long,
    @ColumnInfo(name = "video_bytes") val videoBytes: Long?,
    @ColumnInfo(name = "audio_bytes") val audioBytes: Long?,
    @ColumnInfo(name = "has_text") val hasText: Boolean,
    @ColumnInfo(name = "video_job") val videoJob: Long?,
    @ColumnInfo(name = "video_state") val videoState: JobState?,
    @ColumnInfo(name = "video_error") val videoError: ErrorCode?,
    @ColumnInfo(name = "audio_job") val audioJob: Long?,
    @ColumnInfo(name = "audio_state") val audioState: JobState?,
    @ColumnInfo(name = "audio_error") val audioError: ErrorCode?,
    @ColumnInfo(name = "text_job") val textJob: Long?,
    @ColumnInfo(name = "text_state") val textState: JobState?,
    @ColumnInfo(name = "text_error") val textError: ErrorCode?,
)

private const val ITEMS = """
SELECT c.id, c.platform, COALESCE(c.title, c.shared_title) AS shown_title, c.author, c.duration_ms,
  c.thumb_path, c.thumb_width, c.thumb_height, c.average_color, c.meta_state, c.saved_at, c.watch_state, c.position_ms,
  v.size_bytes AS video_bytes, a.size_bytes AS audio_bytes, t.id IS NOT NULL AS has_text,
  jv.id AS video_job, jv.state AS video_state, jv.error_code AS video_error,
  ja.id AS audio_job, ja.state AS audio_state, ja.error_code AS audio_error,
  jt.id AS text_job, jt.state AS text_state, jt.error_code AS text_error
FROM clip c
LEFT JOIN media_file v ON v.clip_id = c.id AND v.kind = 'VIDEO' AND v.deleted_at IS NULL
LEFT JOIN media_file a ON a.clip_id = c.id AND a.kind = 'AUDIO' AND a.deleted_at IS NULL
LEFT JOIN transcript t ON t.clip_id = c.id
LEFT JOIN job jv ON jv.clip_id = c.id AND jv.type = 'VIDEO'
LEFT JOIN job ja ON ja.clip_id = c.id AND ja.type = 'AUDIO'
LEFT JOIN job jt ON jt.clip_id = c.id AND jt.type = 'TRANSCRIPT'
"""

data class StateCount(@ColumnInfo(name = "watch_state") val watchState: WatchState, val amount: Int)

data class ClipWithAll(
    @Embedded val clip: ClipEntity,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val media: List<MediaFileEntity>,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val jobs: List<JobEntity>,
    @Relation(parentColumn = "id", entityColumn = "clip_id") val transcript: TranscriptEntity?,
)

@Dao
interface LibraryDao {
    /** [sort] is the name of a LibrarySort. [chosen]: at least one of the four "on this phone" filters is set. */
    @Query(
        ITEMS + """
WHERE c.deleted_at IS NULL AND c.watch_state IN (:states)
  AND (:platform IS NULL OR c.platform = :platform)
  AND (NOT :short OR c.duration_ms < 180000)
  AND (NOT :chosen OR (:video AND v.id IS NOT NULL) OR (:audio AND a.id IS NOT NULL) OR (:text AND t.id IS NOT NULL)
    OR (:nothing AND v.id IS NULL AND a.id IS NULL AND t.id IS NULL))
ORDER BY CASE WHEN :sort = 'SHORTEST' THEN c.duration_ms IS NULL END,
  CASE WHEN :sort = 'SHORTEST' THEN c.duration_ms END,
  CASE WHEN :sort = 'OLDEST' THEN c.saved_at END,
  c.saved_at DESC, c.id DESC
""",
    )
    fun items(
        states: List<WatchState>, platform: Platform?, short: Boolean,
        chosen: Boolean, video: Boolean, audio: Boolean, text: Boolean, nothing: Boolean, sort: String,
    ): Flow<List<LibraryItem>>

    @Query(
        ITEMS + """
WHERE c.deleted_at IS NULL AND c.watch_state = 'WATCHING'
ORDER BY c.last_opened_at DESC, c.saved_at DESC, c.id DESC LIMIT 5
""",
    )
    fun continueRow(): Flow<List<LibraryItem>>

    @Query("SELECT watch_state, COUNT(*) AS amount FROM clip WHERE deleted_at IS NULL GROUP BY watch_state")
    fun counts(): Flow<List<StateCount>>

    @Transaction
    @Query("SELECT * FROM clip WHERE id = :id AND deleted_at IS NULL")
    fun clip(id: Long): Flow<ClipWithAll?>

    /** For search results; the caller restores the order. At most 100 ids. */
    @Query(ITEMS + "WHERE c.deleted_at IS NULL AND c.id IN (:ids)")
    suspend fun itemsById(ids: List<Long>): List<LibraryItem>
}
