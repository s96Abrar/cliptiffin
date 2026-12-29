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
    @Query("UPDATE transcript SET clip_id = :clipId WHERE id = :id") suspend fun moveTo(id: Long, clipId: Long)
}
