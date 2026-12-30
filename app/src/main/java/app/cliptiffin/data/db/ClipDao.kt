package app.cliptiffin.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.WatchState

@Dao
interface ClipDao {
    @Insert suspend fun insert(clip: ClipEntity): Long

    @Query("SELECT * FROM clip WHERE media_key = :key")
    suspend fun byKey(key: String): ClipEntity?

    /** Also a deleted clip. For transactions only, never for a screen. */
    @Query("SELECT * FROM clip WHERE id = :id")
    suspend fun byId(id: Long): ClipEntity?

    /** Of every clip, also of one that can still be brought back. */
    @Query("SELECT thumb_path FROM clip WHERE thumb_path IS NOT NULL")
    suspend fun allThumbPaths(): List<String>

    @Query("UPDATE clip SET saved_at = :now, deleted_at = NULL WHERE id = :id")
    suspend fun savedAgain(id: Long, now: Long)

    // Titles
    @Query("UPDATE clip SET title = :title, title_edited = 1 WHERE id = :id AND deleted_at IS NULL")
    suspend fun rename(id: Long, title: String): Int

    @Query(
        """UPDATE clip SET title = NULL, title_edited = 0, meta_state = 'PENDING', meta_error = NULL, meta_attempts = 0
           WHERE id = :id AND title_edited = 1 AND deleted_at IS NULL""",
    )
    suspend fun forgetOwnTitle(id: Long): Int

    // Details. Each keeps an edited title, and none can touch a deleted clip.
    @Query(
        """UPDATE clip SET title = CASE WHEN title_edited = 1 THEN title ELSE COALESCE(:title, title) END,
             author = COALESCE(:author, author), meta_state = 'BASIC', meta_error = NULL
           WHERE id = :id AND deleted_at IS NULL AND meta_state = 'PENDING'""",
    )
    suspend fun applyBasic(id: Long, title: String?, author: String?): Int

    @Query(
        """UPDATE clip SET title = CASE WHEN title_edited = 1 THEN title ELSE COALESCE(:title, title) END,
             author = COALESCE(:author, author), duration_ms = COALESCE(:durationMs, duration_ms),
             sizes_json = COALESCE(:sizesJson, sizes_json),
             meta_state = 'OK', meta_error = NULL, meta_attempts = 0, meta_checked_at = :now
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyDetails(id: Long, title: String?, author: String?, durationMs: Long?, sizesJson: String?, now: Long): Int

    @Query(
        """UPDATE clip SET thumb_path = :path, thumb_width = :width, thumb_height = :height, average_color = :color
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyThumbnail(id: Long, path: String, width: Int, height: Int, color: Int): Int

    /** SQLite reads every value on the right before it writes, so both uses of meta_attempts see the old number. */
    @Query(
        """UPDATE clip SET meta_error = :code, meta_checked_at = :now, meta_attempts = meta_attempts + 1,
             meta_state = CASE WHEN :mayRepeat AND meta_attempts + 1 < 3 THEN meta_state ELSE 'FAILED' END
           WHERE id = :id AND deleted_at IS NULL""",
    )
    suspend fun applyDetailsError(id: Long, code: ErrorCode, mayRepeat: Boolean, now: Long): Int

    @Query(
        """UPDATE clip SET meta_attempts = 0,
             meta_state = CASE WHEN title IS NOT NULL AND title_edited = 0 THEN 'BASIC' ELSE 'PENDING' END
           WHERE id = :id AND deleted_at IS NULL AND meta_state = 'FAILED'""",
    )
    suspend fun retryDetails(id: Long): Int

    @Query(
        """UPDATE clip SET meta_attempts = 0,
             meta_state = CASE WHEN title IS NOT NULL AND title_edited = 0 THEN 'BASIC' ELSE 'PENDING' END
           WHERE deleted_at IS NULL AND meta_state = 'FAILED' AND meta_error NOT IN (:never)
             AND (meta_checked_at IS NULL OR meta_checked_at <= :checkedBefore OR meta_checked_at > :now)""",
    )
    /** A last try in the future means that the clock was set back since: it is not waited for. */
    suspend fun retryAllDetails(never: List<ErrorCode>, checkedBefore: Long, now: Long): Int

    /** What DetailsWorker still has to do, newest first (TRD §7.6). */
    @Query(
        """SELECT * FROM clip WHERE deleted_at IS NULL AND meta_state IN ('PENDING', 'BASIC')
           ORDER BY saved_at DESC, id DESC""",
    )
    suspend fun waitingForDetails(): List<ClipEntity>

    // Resolving and merging
    @Query(
        """UPDATE clip SET media_key = :mediaKey, canonical_url = :canonicalUrl, needs_resolve = 0,
             meta_state = 'PENDING', meta_error = NULL, meta_attempts = 0 WHERE id = :id""",
    )
    suspend fun resolved(id: Long, mediaKey: String, canonicalUrl: String)

    @Query(
        """UPDATE clip SET saved_at = :savedAt, shared_title = :sharedTitle, title = :title, title_edited = :titleEdited,
             watch_state = :watchState, watched_at = :watchedAt, last_opened_at = :lastOpenedAt, position_ms = :positionMs,
             deleted_at = NULL WHERE id = :id""",
    )
    suspend fun merged(
        id: Long, savedAt: Long, sharedTitle: String?, title: String?, titleEdited: Boolean,
        watchState: WatchState, watchedAt: Long?, lastOpenedAt: Long?, positionMs: Long,
    )

    @Query("DELETE FROM clip WHERE id = :id")
    suspend fun deleteNow(id: Long)

    // Watching
    @Query("SELECT id, watch_state FROM clip WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun watchStates(ids: List<Long>): List<IdAndWatchState>

    @Query(
        """UPDATE clip SET watch_state = :state, watched_at = CASE WHEN :state = 'WATCHED' THEN :now END
           WHERE id = :id AND watch_state != :state""",
    )
    suspend fun setWatchState(id: Long, state: WatchState, now: Long)

    @Query("UPDATE clip SET last_opened_at = :now WHERE id IN (:ids)")
    suspend fun opened(ids: List<Long>, now: Long)

    @Query("SELECT last_opened_at FROM clip WHERE id = :id")
    suspend fun lastOpened(id: Long): Long?

    @Query("UPDATE clip SET last_opened_at = :at WHERE id = :id")
    suspend fun setLastOpened(id: Long, at: Long?)

    // Deleting. MAX_IDS ids at most.
    @Query("UPDATE clip SET deleted_at = :now WHERE id IN (:ids) AND deleted_at IS NULL")
    suspend fun hide(ids: List<Long>, now: Long)

    @Query("UPDATE clip SET deleted_at = NULL WHERE id IN (:ids)")
    suspend fun unhide(ids: List<Long>)

    @Query("DELETE FROM clip WHERE deleted_at <= :limit")
    suspend fun purge(limit: Long): Int

    @Query("SELECT EXISTS (SELECT 1 FROM clip WHERE id = :id AND deleted_at IS NULL)")
    suspend fun isThere(id: Long): Boolean

    // The search row (DATA-6)
    @Insert suspend fun insertSearchRow(row: ClipFtsEntity)

    @Query("UPDATE clip_fts SET title = :title, author = :author WHERE rowid = :id")
    suspend fun updateSearchTitle(id: Long, title: String, author: String)

    @Query("UPDATE clip_fts SET body = :body WHERE rowid = :id")
    suspend fun updateSearchBody(id: Long, body: String)

    @Query("DELETE FROM clip_fts WHERE rowid = :id")
    suspend fun deleteSearchRow(id: Long)

    @Query("DELETE FROM clip_fts WHERE rowid IN (SELECT id FROM clip WHERE deleted_at <= :limit)")
    suspend fun purgeSearchRows(limit: Long)
}

data class IdAndWatchState(val id: Long, @androidx.room.ColumnInfo(name = "watch_state") val watchState: WatchState)
