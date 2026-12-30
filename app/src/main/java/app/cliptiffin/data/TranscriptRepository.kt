package app.cliptiffin.data

import androidx.room.withTransaction
import app.cliptiffin.core.Clock
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.SegmentEntity
import app.cliptiffin.data.db.TranscriptEntity
import app.cliptiffin.transcript.Segment
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class TranscriptRepository(private val db: ClipTiffinDatabase, private val clock: Clock) {
    private val dao = db.transcripts()

    fun transcript(clipId: Long): Flow<TranscriptView?> = dao.ofClip(clipId).map { found ->
        found?.let {
            TranscriptView(
                it.transcript.language, it.transcript.source,
                it.segments.sortedBy { line -> line.idx }.map { line -> Segment(line.startMs, line.endMs, line.text) },
            )
        }
    }.distinctUntilChanged().flowOn(db.queryExecutor.asCoroutineDispatcher())

    /** About what all texts take on the phone. */
    fun bytes(): Flow<Long> = dao.bytes().distinctUntilChanged()

    /** The clip may be gone by now. Then nothing is stored. */
    suspend fun replace(clipId: Long, language: String?, source: TranscriptSource, segments: List<Segment>) = db.withTransaction {
        if (!db.clips().isThere(clipId)) return@withTransaction
        val lines = segments.map { it.copy(text = oneLine(it.text)) }
        dao.deleteOfClip(clipId)
        val id = dao.insert(TranscriptEntity(clipId = clipId, language = language, source = source, createdAt = clock.now()))
        dao.insertSegments(lines.mapIndexed { idx, line ->
            SegmentEntity(transcriptId = id, idx = idx, startMs = line.startMs, endMs = line.endMs, text = line.text)
        })
        db.clips().updateSearchBody(clipId, searchBody(lines.map { it.text }))
    }

    suspend fun remove(clipId: Long) = db.withTransaction {
        dao.deleteOfClip(clipId)
        db.clips().updateSearchBody(clipId, "")
    }
}
