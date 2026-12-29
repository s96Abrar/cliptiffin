package app.cliptiffin.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update

/** For the library file only (TRD section 9C). Pages by id, so an export never holds more than a page. */
@Dao
interface TransferDao {
    @Query("SELECT * FROM clip WHERE deleted_at IS NULL AND id > :after ORDER BY id LIMIT :amount")
    suspend fun page(after: Long, amount: Int): List<ClipEntity>

    @Query("SELECT * FROM transcript WHERE clip_id = :clipId")
    suspend fun transcript(clipId: Long): TranscriptEntity?

    @Query("SELECT * FROM transcript_segment WHERE transcript_id = :transcriptId ORDER BY idx")
    suspend fun segments(transcriptId: Long): List<SegmentEntity>

    @Update suspend fun update(clip: ClipEntity)
}
