package app.cliptiffin.data

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import androidx.room.withTransaction
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.Clock
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.SegmentEntity
import app.cliptiffin.data.db.TranscriptEntity
import app.cliptiffin.link.LinkParser
import app.cliptiffin.link.ParsedLink
import app.cliptiffin.transcript.Segment
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.withContext

data class ImportSummary(val added: Int, val updated: Int, val skipped: Int)

/** The library as one JSON file, out and in. TRD section 9C. Neither direction ever holds the whole library in memory. */
class LibraryTransfer(
    private val db: ClipTiffinDatabase,
    private val details: DetailsScheduler,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
) {
    private val transfer = db.transfer()
    private val clips = db.clips()
    private val transcripts = db.transcripts()

    /** Returns how many clips were written. The caller opened [out] and closes it. */
    suspend fun export(out: OutputStream): Int = withContext(dispatchers.io) {
        val json = JsonWriter(out.bufferedWriter())
        var written = 0
        json.beginObject()
        json.name("format").value(FORMAT)
        json.name("version").value(VERSION)
        json.name("exportedAt").value(clock.now())
        json.name("clips").beginArray()
        var after = 0L
        while (true) {
            val page = transfer.page(after, PAGE).ifEmpty { break }
            page.forEach { json.write(it, transfer.transcript(it.id)) }
            written += page.size
            after = page.last().id
        }
        json.endArray().endObject().flush()
        written
    }

    private suspend fun JsonWriter.write(clip: ClipEntity, transcript: TranscriptEntity?) {
        beginObject()
        name("link").value(clip.canonicalUrl)
        name("sharedLink").value(clip.originalUrl)
        name("title").value(clip.title)
        name("titleEdited").value(clip.titleEdited)
        name("sharedTitle").value(clip.sharedTitle)
        name("author").value(clip.author)
        name("durationMs").value(clip.durationMs)
        name("savedAt").value(clip.savedAt)
        name("watchState").value(clip.watchState.name)
        name("watchedAt").value(clip.watchedAt)
        name("positionMs").value(clip.positionMs)
        name("transcript")
        if (transcript == null) {
            nullValue()
        } else {
            beginObject()
            name("language").value(transcript.language)
            name("source").value(transcript.source.name)
            name("segments").beginArray()
            transfer.segments(transcript.id).forEach { beginArray().value(it.startMs).value(it.endMs).value(it.text).endArray() }
            endArray()
            endObject()
        }
        endObject()
    }

    /**
     * Two rounds over a private copy: the first only checks, so a file that is broken near its end changes nothing.
     * The file may come from anybody. Nothing in it is believed; [LinkParser] decides what is a clip.
     */
    suspend fun import(input: InputStream): Outcome<ImportSummary> = withContext(dispatchers.io) {
        val copy = File.createTempFile("import", ".json")
        try {
            if (!copy(input, copy) || !check(copy)) return@withContext Outcome.Err(AppError(ErrorCode.BAD_LIBRARY_FILE))
            val answer = store(copy)
            if (answer.added > 0) details.schedule()
            Outcome.Ok(answer)
        } finally {
            copy.delete()
        }
    }

    /**
     * False when the file is too large, or a text, a bare word or the nesting in it is: a reader has to hold a whole
     * text or word in memory, and remembers every bracket that is still open.
     */
    private fun copy(input: InputStream, to: File): Boolean = to.outputStream().use { out ->
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        var text = 0
        var bare = 0
        var depth = 0
        var inText = false
        var escaped = false
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > MOST_BYTES) return@use false
            for (i in 0 until read) {
                val byte = buffer[i].toInt()
                when {
                    !inText -> if (byte == QUOTE) { inText = true; text = 0 }
                    escaped -> escaped = false
                    byte == BACKSLASH -> escaped = true
                    byte == QUOTE -> inText = false
                }
                if (inText && ++text > MOST_TEXT_BYTES) return@use false
                if (!inText) {
                    when (byte.toChar()) {
                        '[', '{' -> if (++depth > MOST_DEPTH) return@use false
                        ']', '}' -> depth--
                    }
                    // Numbers, true, false and null.
                    bare = if (byte.toChar() in BETWEEN) 0 else bare + 1
                    if (bare > MOST_BARE_BYTES) return@use false
                }
            }
            out.write(buffer, 0, read)
        }
        true
    }

    /** Reads to the last character and writes nothing. */
    private fun check(file: File): Boolean = try {
        var format: String? = null
        var version = 0L
        var amount = -1
        JsonReader(file.bufferedReader()).use { json ->
            json.readObject { name ->
                when (name) {
                    "format" -> format = json.text()
                    "version" -> version = json.number() ?: 0
                    // A second list would have its own count, and both would be read.
                    "clips" -> if (amount >= 0) {
                        return false
                    } else if (json.peek() == JsonToken.BEGIN_ARRAY) {
                        amount = 0
                        json.readArray { if (++amount > MOST_CLIPS) return false; json.skipValue() }
                    } else {
                        json.skipValue()
                    }
                    else -> json.skipValue()
                }
            }
            format == FORMAT && version in 1..VERSION && amount >= 0 && json.peek() == JsonToken.END_DOCUMENT
        }
    } catch (_: IOException) {
        false                                                       // no JSON, or it ends too early
    } catch (_: IllegalStateException) {
        false                                                       // something other than an object at the start
    }

    private suspend fun store(file: File): ImportSummary {
        var added = 0
        var updated = 0
        var skipped = 0
        val batch = mutableListOf<Incoming>()
        suspend fun write() {
            if (batch.isEmpty()) return
            db.withTransaction {
                batch.forEach {
                    when (put(it)) {
                        true -> added++
                        false -> updated++
                        null -> Unit
                    }
                }
            }
            batch.clear()
        }
        JsonReader(file.bufferedReader()).use { json ->
            json.readObject { name ->
                if (name == "clips") {
                    json.readArray {
                        val clip = json.clip()
                        if (clip == null) skipped++ else batch += clip
                        if (batch.size >= BATCH || batch.sumOf { it.lines.size } > BATCH_LINES) write()
                    }
                } else {
                    json.skipValue()
                }
            }
        }
        write()
        return ImportSummary(added, updated, skipped)
    }

    /** One clip of the file, with every value checked. */
    private class Incoming(
        val link: ParsedLink, val title: String?, val titleEdited: Boolean, val sharedTitle: String?, val author: String?, val durationMs: Long?,
        val savedAt: Long?, val watchState: WatchState, val watchedAt: Long?, val positionMs: Long,
        val language: String?, val source: TranscriptSource, val lines: List<Segment>,
    )

    private suspend fun JsonReader.clip(): Incoming? {
        var link: String? = null
        var sharedLink: String? = null
        var title: String? = null
        var edited = false
        var sharedTitle: String? = null
        var author: String? = null
        var duration: Long? = null
        var savedAt: Long? = null
        var state = WatchState.NOT_WATCHED
        var watchedAt: Long? = null
        var position = 0L
        var language: String? = null
        var source = TranscriptSource.IMPORTED
        var lines = emptyList<Segment>()
        if (peek() != JsonToken.BEGIN_OBJECT) {
            skipValue()
            return null
        }
        readObject { name ->
            when (name) {
                "link" -> link = text()
                "sharedLink" -> sharedLink = text()
                "title" -> title = words()
                "titleEdited" -> edited = yes()
                "sharedTitle" -> sharedTitle = words()
                "author" -> author = words()
                "durationMs" -> duration = number()?.takeIf { it > 0 }
                "savedAt" -> savedAt = time()
                "watchState" -> state = text().let { word -> WatchState.entries.firstOrNull { it.name == word } } ?: WatchState.NOT_WATCHED
                "watchedAt" -> watchedAt = time()
                "positionMs" -> position = number()?.takeIf { it > 0 } ?: 0
                "transcript" -> if (peek() == JsonToken.BEGIN_OBJECT) {
                    readObject { part ->
                        when (part) {
                            "language" -> language = text()?.take(MOST_LANGUAGE)
                            "source" -> source = text().let { word -> TranscriptSource.entries.firstOrNull { it.name == word } } ?: TranscriptSource.IMPORTED
                            "segments" -> lines = lines()
                            else -> skipValue()
                        }
                    }
                } else {
                    skipValue()
                }
                else -> skipValue()
            }
        }
        val parsed = parse(link) ?: return null
        // The address as shared is opened and passed on too, so it has to be one of the same site.
        val shared = parse(sharedLink)?.takeIf { it.platform == parsed.platform }
        return Incoming(
            parsed.copy(originalUrl = shared?.originalUrl ?: parsed.originalUrl), title, edited && title != null, sharedTitle, author, duration,
            savedAt, state, if (state == WatchState.WATCHED) watchedAt ?: clock.now() else null, position, language, source, lines,
        )
    }

    private fun parse(link: String?): ParsedLink? = (link?.let(LinkParser::parse) as? Outcome.Ok)?.value

    private suspend fun JsonReader.lines(): List<Segment> {
        if (peek() != JsonToken.BEGIN_ARRAY) {
            skipValue()
            return emptyList()
        }
        val lines = mutableListOf<Segment>()
        readArray {
            if (peek() != JsonToken.BEGIN_ARRAY || lines.size >= MOST_LINES) return@readArray skipValue()
            var index = 0
            var start: Long? = null
            var end: Long? = null
            var text: String? = null
            readArray {
                when (index++) {
                    0 -> start = number()?.takeIf { it >= 0 }
                    1 -> end = number()?.takeIf { it >= 0 }
                    2 -> text = text()?.let(::oneLine)?.trim()?.take(MOST_LINE)?.ifEmpty { null }
                    else -> skipValue()
                }
            }
            val from = start ?: return@readArray
            lines += Segment(from, maxOf(from, end ?: from), text ?: return@readArray)
        }
        return lines
    }

    /** True: added. False: changed. Null: nothing to do. In a transaction. */
    private suspend fun put(new: Incoming): Boolean? {
        val old = clips.byKey(new.link.mediaKey)
        if (old == null || old.deletedAt != null) {
            // One in the bin comes back as it was, then takes what the file knows better.
            if (old != null) merge(old, new) else insert(new)
            return true
        }
        return if (merge(old, new)) false else null
    }

    private suspend fun insert(new: Incoming) {
        val id = clips.insert(
            ClipEntity(
                mediaKey = new.link.mediaKey, platform = new.link.platform, canonicalUrl = new.link.canonicalUrl, originalUrl = new.link.originalUrl,
                needsResolve = new.link.needsResolve, title = new.title, titleEdited = new.titleEdited, sharedTitle = new.sharedTitle, author = new.author,
                durationMs = new.durationMs, savedAt = new.savedAt ?: clock.now(), watchState = new.watchState, watchedAt = new.watchedAt, positionMs = new.positionMs,
            ),
        )
        clips.insertSearchRow(ClipFtsEntity(id, searchable((new.title ?: new.sharedTitle).orEmpty()), searchable(new.author.orEmpty()), ""))
        addTranscript(id, new)
    }

    private suspend fun merge(old: ClipEntity, new: Incoming): Boolean {
        val further = new.watchState > old.watchState
        val changed = old.copy(
            savedAt = maxOf(old.savedAt, new.savedAt ?: 0),
            watchState = if (further) new.watchState else old.watchState,
            watchedAt = if (further) new.watchedAt else old.watchedAt,
            author = old.author ?: new.author,
            title = if (new.titleEdited && !old.titleEdited) new.title else old.title,
            titleEdited = old.titleEdited || new.titleEdited,
            deletedAt = null,
        )
        val newClip = changed != old
        if (newClip) {
            transfer.update(changed)
            clips.updateSearchTitle(old.id, searchable((changed.title ?: changed.sharedTitle).orEmpty()), searchable(changed.author.orEmpty()))
        }
        val newText = new.lines.isNotEmpty() && transcripts.idOfClip(old.id) == null
        if (newText) addTranscript(old.id, new)
        return newClip || newText
    }

    private suspend fun addTranscript(clipId: Long, new: Incoming) {
        if (new.lines.isEmpty()) return
        val id = transcripts.insert(TranscriptEntity(clipId = clipId, language = new.language, source = new.source, createdAt = clock.now()))
        transcripts.insertSegments(new.lines.mapIndexed { index, line -> SegmentEntity(transcriptId = id, idx = index, startMs = line.startMs, endMs = line.endMs, text = line.text) })
        clips.updateSearchBody(clipId, searchBody(new.lines.map { it.text }))
    }

    // A value of another kind than expected counts as missing.
    private fun JsonReader.text(): String? = if (peek() == JsonToken.STRING) nextString() else null.also { skipValue() }
    private fun JsonReader.words(): String? = text()?.let(::oneLine)?.trim()?.take(MOST_WORDS)?.ifEmpty { null }
    private fun JsonReader.yes(): Boolean = if (peek() == JsonToken.BOOLEAN) nextBoolean() else false.also { skipValue() }

    private fun JsonReader.number(): Long? = if (peek() != JsonToken.NUMBER) {
        null.also { skipValue() }
    } else {
        val written = nextString()
        written.toLongOrNull() ?: written.toDoubleOrNull()?.takeIf { it > -MOST_NUMBER && it < MOST_NUMBER }?.toLong()
    }

    /** A moment that has been. One in the future would keep a clip on top of the library for good. */
    private fun JsonReader.time(): Long? = number()?.takeIf { it in 1..clock.now() }

    private inline fun JsonReader.readObject(field: (String) -> Unit) {
        beginObject()
        while (hasNext()) field(nextName())
        endObject()
    }

    private inline fun JsonReader.readArray(item: () -> Unit) {
        beginArray()
        while (hasNext()) item()
        endArray()
    }

    companion object {
        private const val FORMAT = "cliptiffin-library"
        private const val VERSION = 1L
        private const val PAGE = 100
        private const val BATCH = 200
        private const val BATCH_LINES = 50_000
        private const val MOST_BYTES = 100_000_000L
        private const val MOST_TEXT_BYTES = 1_000_000
        private const val MOST_DEPTH = 32
        private const val MOST_BARE_BYTES = 100
        private const val BETWEEN = " \t\r\n,:[]{}\""
        private const val MOST_CLIPS = 20_000
        private const val MOST_LINES = 100_000
        private const val MOST_LINE = 5_000
        private const val MOST_WORDS = 500
        private const val MOST_LANGUAGE = 20
        private const val MOST_NUMBER = 1e15
        private const val QUOTE = '"'.code
        private const val BACKSLASH = '\\'.code
    }
}
