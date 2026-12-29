package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.SearchMatch
import app.cliptiffin.transcript.Segment
import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val MAX_HITS = 100

class SearchRepository(private val db: ClipTiffinDatabase) {
    private val dao = db.search()

    /** One transaction, so that a transcript replaced meanwhile can't give a wrong line. */
    suspend fun search(text: String): List<SearchHit> {
        val words = searchWords(text) ?: return emptyList()
        return db.withTransaction {
            val best = dao.matches(words).map { it to foundIn(it) }
                .sortedWith(compareBy<Pair<SearchMatch, FoundIn>> { it.second }.thenByDescending { it.first.savedAt }.thenByDescending { it.first.clipId })
                .take(MAX_HITS)
            val rows = db.library().itemsById(best.map { it.first.clipId }).associateBy { it.id }
            val inText = best.filter { it.second == FoundIn.TEXT }.map { it.first.clipId }
            val firstHits = dao.firstHits(words, inText).associate { it.clipId to it.hit }
            best.mapNotNull { (match, foundIn) ->
                val row = rows[match.clipId]?.toRow() ?: return@mapNotNull null
                val hit = firstHits[match.clipId] ?: return@mapNotNull SearchHit(row, foundIn, null, emptyList())
                val idx = dao.lineAt(match.clipId, byteOffset = hit.split(' ')[2].toInt())
                val lines = dao.lines(match.clipId, idx - 1, idx + 1)
                SearchHit(row, foundIn, idx, lines.map { Segment(it.startMs, it.endMs, it.text) })
            }
        }
    }

    /** The first column in which any of the words was found. */
    private fun foundIn(match: SearchMatch): FoundIn {
        val numbers = ByteBuffer.wrap(match.columns).order(ByteOrder.nativeOrder()).asIntBuffer()
        var columns = 0
        while (numbers.hasRemaining()) columns = columns or numbers.get()
        return FoundIn.entries.first { columns and (1 shl it.ordinal) != 0 }
    }
}
