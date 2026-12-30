package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

data class SegmentItem(
    @ColumnInfo(name = "transcript_id") val transcriptId: Long,
    val idx: Int,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,
)

data class TranscriptWithSegments(
    @Embedded val transcript: TranscriptEntity,
    @Relation(entity = SegmentEntity::class, parentColumn = "id", entityColumn = "transcript_id") val segments: List<SegmentItem>,
)

@Dao
interface TranscriptDao {
    @Transaction
    @Query("SELECT t.* FROM transcript t JOIN clip c ON c.id = t.clip_id WHERE t.clip_id = :clipId AND c.deleted_at IS NULL")
    fun ofClip(clipId: Long): Flow<TranscriptWithSegments?>

    @Query("SELECT id FROM transcript WHERE clip_id = :clipId") suspend fun idOfClip(clipId: Long): Long?
    @Insert suspend fun insert(transcript: TranscriptEntity): Long
    @Insert suspend fun insertSegments(segments: List<SegmentEntity>)
    @Query("DELETE FROM transcript WHERE clip_id = :clipId") suspend fun deleteOfClip(clipId: Long): Int
    @Query("SELECT s.text FROM transcript_segment s JOIN transcript t ON t.id = s.transcript_id WHERE t.clip_id = :clipId ORDER BY s.idx")
    suspend fun texts(clipId: Long): List<String>
    /**
     * About what the texts take in this database. Android's SQLite can't tell the size of a table, so it is worked out: every
     * byte of a line is stored twice and is in the search index, which comes to 3, and every line has its numbers and its
     * place in an index, about 40. TranscriptSizeTest holds this against the size of a real database.
     */
    @Query(
        """SELECT COALESCE(SUM(LENGTH(CAST(s.text AS BLOB)) * 3 + 40), 0) FROM transcript_segment s
           JOIN transcript t ON t.id = s.transcript_id JOIN clip c ON c.id = t.clip_id WHERE c.deleted_at IS NULL""",
    )
    fun bytes(): Flow<Long>
    @Query("UPDATE transcript SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)
}
