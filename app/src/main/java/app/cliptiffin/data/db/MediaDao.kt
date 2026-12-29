package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import kotlinx.coroutines.flow.Flow

data class KindBytes(val kind: MediaKind, val bytes: Long)

data class StoredFileItem(
    @ColumnInfo(name = "media_id") val mediaId: Long,
    @ColumnInfo(name = "clip_id") val clipId: Long,
    @ColumnInfo(name = "clip_title") val clipTitle: String?,
    val platform: Platform,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    @ColumnInfo(name = "thumb_path") val thumbPath: String?,
    val kind: MediaKind,
    @ColumnInfo(name = "size_bytes") val sizeBytes: Long,
    @ColumnInfo(name = "is_protected") val isProtected: Boolean,
    @ColumnInfo(name = "last_used_at") val lastUsedAt: Long,
    @ColumnInfo(name = "watch_state") val watchState: WatchState,
    @ColumnInfo(name = "watched_at") val watchedAt: Long?,
    @ColumnInfo(name = "has_active_job") val hasActiveJob: Boolean,
)

private const val COLUMNS = """
SELECT m.id AS media_id, m.clip_id, COALESCE(c.title, c.shared_title) AS clip_title, c.platform, c.saved_at, c.thumb_path,
  m.kind, m.size_bytes, m.is_protected, m.last_used_at, c.watch_state, c.watched_at,
  EXISTS (SELECT 1 FROM job j WHERE j.clip_id = m.clip_id AND j.state IN ('QUEUED', 'RUNNING')) AS has_active_job
FROM media_file m JOIN clip c ON c.id = m.clip_id
"""

private const val STORED_FILES = COLUMNS + " WHERE m.deleted_at IS NULL AND c.deleted_at IS NULL ORDER BY m.size_bytes DESC, m.id"

@Dao
interface MediaDao {
    @Insert suspend fun insert(file: MediaFileEntity): Long

    /** Hidden rows too: the unique index counts them. */
    @Query("SELECT * FROM media_file WHERE clip_id = :clipId")
    suspend fun allOfClip(clipId: Long): List<MediaFileEntity>

    @Query("SELECT * FROM media_file WHERE clip_id = :clipId AND kind = :kind")
    suspend fun ofKind(clipId: Long, kind: MediaKind): MediaFileEntity?

    @Query("DELETE FROM media_file WHERE id = :id")
    suspend fun deleteNow(id: Long)

    @Query("UPDATE media_file SET clip_id = :clipId WHERE id = :id")
    suspend fun moveTo(id: Long, clipId: Long)

    // The same files as the list: none of a clip that was deleted a moment ago and can still be brought back.
    @Query("SELECT m.kind, SUM(m.size_bytes) AS bytes FROM media_file m JOIN clip c ON c.id = m.clip_id WHERE m.deleted_at IS NULL AND c.deleted_at IS NULL GROUP BY m.kind")
    fun bytesByKind(): Flow<List<KindBytes>>

    @Query(STORED_FILES) fun storedFiles(): Flow<List<StoredFileItem>>
    @Query(STORED_FILES) suspend fun storedFilesNow(): List<StoredFileItem>

    /** One of them as it is now, also while it is hidden. */
    @Query(COLUMNS + " WHERE m.id = :mediaId")
    suspend fun fileNow(mediaId: Long): List<StoredFileItem>

    @Query("UPDATE media_file SET is_protected = :value, last_used_at = MAX(last_used_at, :now) WHERE id = :id")
    suspend fun setProtected(id: Long, value: Boolean, now: Long)

    @Query("UPDATE media_file SET last_used_at = :now WHERE id = :id")
    suspend fun touch(id: Long, now: Long)

    // Removing. MAX_IDS ids at most.
    @Query("SELECT COALESCE(SUM(size_bytes), 0) FROM media_file WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun bytesOf(ids: List<Long>): Long

    @Query("UPDATE media_file SET deleted_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun hide(ids: List<Long>, now: Long)

    /** Somebody wanted them back a moment ago, so they count as used. */
    @Query("UPDATE media_file SET deleted_at = NULL, last_used_at = :now WHERE id IN (:ids) AND deleted_at IS NOT NULL")
    suspend fun unhide(ids: List<Long>, now: Long)

    @Query("UPDATE media_file SET last_used_at = :now WHERE clip_id IN (:clipIds)")
    suspend fun touchOfClips(clipIds: List<Long>, now: Long)

    /** Hidden at or before [limit], or in the future: then the clock was set back since. */
    @Query("SELECT id FROM media_file WHERE deleted_at <= :limit UNION ALL SELECT id FROM media_file WHERE deleted_at > :now")
    suspend fun hiddenBefore(limit: Long, now: Long): List<Long>

    @Query("SELECT id FROM media_file ORDER BY id")
    suspend fun allIds(): List<Long>

    @Query("SELECT uri FROM media_file WHERE id = :id")
    suspend fun uriOf(id: Long): String?

    @Query("SELECT uri FROM media_file WHERE id = :id AND deleted_at IS NOT NULL")
    suspend fun uriOfHidden(id: Long): String?

    /** Its file couldn't be deleted. */
    @Query("UPDATE media_file SET deleted_at = NULL WHERE id = :id")
    suspend fun giveBack(id: Long)
}
