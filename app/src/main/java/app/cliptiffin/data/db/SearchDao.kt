package app.cliptiffin.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Query

/** [columns]: one 32-bit number for each searched word, in the byte order of the phone. Bit 0 title, bit 1 author, bit 2 body. */
class SearchMatch(
    @ColumnInfo(name = "clip_id") val clipId: Long,
    @ColumnInfo(name = "saved_at") val savedAt: Long,
    val columns: ByteArray,
)

/** [hit] is "column word byteOffset size" of the first hit, then the start of the next ones. */
data class FirstHit(@ColumnInfo(name = "clip_id") val clipId: Long, val hit: String)

data class LineAround(
    val idx: Int,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,
)

@Dao
interface SearchDao {
    /** Every clip that has all words. matchinfo reads only the index; offsets would read every text again and is 5 times slower. */
    @Query(
        """SELECT clip_fts.rowid AS clip_id, c.saved_at, matchinfo(clip_fts, 'b') AS columns
           FROM clip_fts CROSS JOIN clip c ON c.id = clip_fts.rowid
           WHERE clip_fts MATCH :words AND c.deleted_at IS NULL""",
    )
    suspend fun matches(words: String): List<SearchMatch>

    /**
     * The first hit in each of these clips, for clips with hits in the text only: offsets() goes column by column, so its
     * first four numbers are then the first hit in the text. Never read more of it: it can be megabytes long.
     * The + keeps SQLite from searching once for each id.
     */
    @Query(
        """SELECT rowid AS clip_id, substr(offsets(clip_fts), 1, 48) AS hit FROM clip_fts
           WHERE clip_fts MATCH :words AND +rowid IN (:ids)""",
    )
    suspend fun firstHits(words: String, ids: List<Long>): List<FirstHit>

    /** Line breaks before [byteOffset] in the stored text. That is the segment's idx. Counted in SQLite: a text can be 2 MB. */
    @Query(
        """SELECT length(CAST(head AS TEXT)) - length(replace(CAST(head AS TEXT), char(10), ''))
           FROM (SELECT substr(CAST(body AS BLOB), 1, :byteOffset) AS head FROM clip_fts WHERE rowid = :clipId)""",
    )
    suspend fun lineAt(clipId: Long, byteOffset: Int): Int

    @Query(
        """SELECT s.idx, s.start_ms, s.end_ms, s.text FROM transcript t JOIN transcript_segment s ON s.transcript_id = t.id
           WHERE t.clip_id = :clipId AND s.idx BETWEEN :from AND :to ORDER BY s.idx""",
    )
    suspend fun lines(clipId: Long, from: Int, to: Int): List<LineAround>
}
