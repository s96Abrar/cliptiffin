package app.cliptiffin.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** How long Undo is possible. A purge leaves younger deletions alone. */
const val UNDO_MS = 10_000L

/** Files still to be deleted. Always written in the transaction that removes the row pointing at the file. */
@Dao
interface TrashDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(files: List<TrashEntity>)

    @Query("SELECT uri FROM file_trash ORDER BY created_at, uri")
    suspend fun all(): List<String>

    @Query("DELETE FROM file_trash WHERE uri = :uri")
    suspend fun remove(uri: String)

    /** Everything on the phone that belongs to clips deleted at or before [limit]. Run it before ClipDao.purge. */
    @Query(
        """INSERT OR IGNORE INTO file_trash (uri, created_at)
           SELECT uri, :now FROM media_file WHERE clip_id IN (SELECT id FROM clip WHERE deleted_at <= :limit)
           UNION SELECT output_uri, :now FROM job
             WHERE output_uri IS NOT NULL AND clip_id IN (SELECT id FROM clip WHERE deleted_at <= :limit)
           UNION SELECT thumb_path, :now FROM clip WHERE deleted_at <= :limit AND thumb_path IS NOT NULL
           UNION SELECT 'export/' || id, :now FROM clip WHERE deleted_at <= :limit""",
    )
    suspend fun addFilesOfPurgedClips(limit: Long, now: Long)

    @Query(
        """INSERT OR IGNORE INTO file_trash (uri, created_at)
           SELECT uri, :now FROM media_file WHERE deleted_at <= :limit""",
    )
    suspend fun addRemovedFiles(limit: Long, now: Long)
}
