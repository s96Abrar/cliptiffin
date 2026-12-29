package app.cliptiffin.ui.transcript

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.data.TranscriptView
import app.cliptiffin.files.FileNames
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.transcript.Folded
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.transcript.Segment
import app.cliptiffin.transcript.TranscriptExporter
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.watch.FinishedPrompt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What a tap on a line does. */
enum class LineTarget { STORED_COPY, YOUTUBE, NOTHING }

/** S-04. */
sealed interface TranscriptUiState {
    data object Loading : TranscriptUiState
    /** The clip was deleted meanwhile: leave the screen. */
    data object Gone : TranscriptUiState
    /** The clip has no text (any more): text_gone and "Get text". */
    data object Missing : TranscriptUiState

    /**
     * [hasTimes]: false hides the pills, "Hide times" and "Save as .srt". [matches] are the numbers of the lines that have [query];
     * [currentMatch] is a place in that list, or -1. [startLine] is where the list begins when it is drawn for the first time.
     */
    data class Ready(
        val row: ClipRow, val transcript: TranscriptView, val hasTimes: Boolean, val showTimes: Boolean, val query: String, val matches: List<Int>,
        val currentMatch: Int, val linesOpen: LineTarget, val startLine: Int,
    ) : TranscriptUiState
}

class TranscriptViewModel(
    private val asked: Long,
    /** From the player: the time that is heard. */
    private val atMs: Long?,
    /** From a search result: the number of the line. It counts before [atMs], and also works for a text without times. */
    private val line: Int?,
    private val clips: ClipRepository,
    private val transcripts: TranscriptRepository,
    private val jobs: JobRepository,
    private val finished: FinishedPrompt,
    private val files: ContentResolver,
    private val messages: Messages,
    private val moved: MovedClips,
    private val dispatchers: AppDispatchers,
    private val saved: SavedStateHandle,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val clipId get() = moved.current(asked)

    /** [match] is null until the owner has moved: then the first match after the first line that is seen is the current one. */
    private data class Finding(val query: String = "", val match: Int? = null)
    private class Text(val view: TranscriptView?) {
        val hasTimes = view != null && view.segments.any { it.startMs >= 0 }
        /** Made once, by the first search. A long text takes a moment. */
        val folded by lazy { view?.segments.orEmpty().map { Folded(it.text) } }
    }
    private class Found(val query: String, val lines: List<Int>)

    private val finding = MutableStateFlow(Finding())
    private val showTimes = saved.getStateFlow(TIMES, true)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val id = moved.follow(asked).distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    private val text = id.flatMapLatest { transcripts.transcript(it) }.map(::Text).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val matches = combine(text, finding.map { it.query }.distinctUntilChanged()) { text, query -> text to query }
        .mapLatest { (text, query) -> Found(query, if (text == null) emptyList() else linesWith(text, query)) }
        .flowOn(dispatchers.default)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TranscriptUiState> = combine(id.flatMapLatest { clips.clip(it) }, text, finding, matches, showTimes) { clip, text, finding, found, times ->
        when {
            clip == null -> TranscriptUiState.Gone
            text == null -> TranscriptUiState.Loading
            text.view == null -> TranscriptUiState.Missing
            else -> {
                // The answer to the last query stays until the next one is there.
                val lines = found.lines.filter { it < text.view.segments.size }
                TranscriptUiState.Ready(
                    clip.row, text.view, text.hasTimes, times && text.hasTimes, finding.query, lines,
                    currentMatch = if (lines.isEmpty()) -1 else (finding.match ?: 0).coerceIn(lines.indices),
                    linesOpen = targetOf(clip, text.hasTimes), startLine = startLine(text.view.segments, line, atMs),
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TranscriptUiState.Loading)

    private suspend fun linesWith(text: Text, query: String): List<Int> {
        val part = Folded(query.trim()).text
        if (part.isEmpty()) return emptyList()
        return buildList {
            text.folded.forEachIndexed { index, folded ->
                if (index % 500 == 0) kotlinx.coroutines.yield()        // the next letter stops this one
                if (part in folded.text) add(index)
            }
        }
    }

    fun find(query: String) {
        finding.value = Finding(query.take(MOST_QUERY))
    }

    /** [step]: 1 for the next match, -1 for the previous one. Goes round. */
    fun move(step: Int) {
        val ready = state.value as? TranscriptUiState.Ready ?: return
        if (ready.matches.isNotEmpty()) finding.update { it.copy(match = Math.floorMod(ready.currentMatch + step, ready.matches.size)) }
    }

    fun toggleTimes() {
        saved[TIMES] = !showTimes.value
    }

    /** For a line of a clip that isn't stored: its site, at that second. Null when nothing can open it. */
    suspend fun openOutside(startMs: Long): Intent? = finished.open(clipId, atSeconds = (startMs / 1000).toInt())

    suspend fun notOpened() = finished.notOpened(clipId)

    /** The whole text for the clipboard, with the times that are shown; null when it is too long for one (Android would close the app). */
    suspend fun copyAll(): String? {
        val ready = state.value as? TranscriptUiState.Ready ?: return null
        val text = withContext(dispatchers.default) { TranscriptExporter.toTxt(ready.transcript.segments, ready.showTimes) }
        if (text.length <= MOST_COPIED) return text
        messages.show(Words.text(R.string.text_too_long_copy))
        return null
    }

    /** For Android's "save as" dialog. */
    fun suggestedName(srt: Boolean): String {
        val row = (state.value as? TranscriptUiState.Ready)?.row
        return FileNames.forMedia(row?.title, "", if (srt) "srt" else "txt")
    }

    fun saveAs(to: Uri, srt: Boolean) {
        val ready = state.value as? TranscriptUiState.Ready ?: return
        appScope.launch(dispatchers.io) {
            val done = try {
                val text = if (srt) TranscriptExporter.toSrt(ready.transcript.segments) else TranscriptExporter.toTxt(ready.transcript.segments, ready.showTimes)
                // "wt": cuts off what is left of a longer file that is overwritten.
                files.openOutputStream(to, "wt")?.use { it.write(text.encodeToByteArray()) } != null
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            messages.show(Words.text(if (done) R.string.snack_text_saved else R.string.snack_export_failed))
        }
    }

    /** After the question "Remove the text?". */
    fun remove() {
        val clip = clipId
        appScope.launch { transcripts.remove(clip) }
    }

    /** "Get text" on a page whose text has gone. */
    fun getAgain() {
        val clip = clipId
        appScope.launch { jobs.enqueue(clip, JobType.TRANSCRIPT) }
    }

    companion object {
        private const val TIMES = "times"
        private const val MOST_QUERY = 200
        /** The clipboard goes through a channel of 1 MB that all apps share. A character takes two bytes, and some keyboards copy it again. */
        const val MOST_COPIED = 100_000
    }
}

/** A stored copy plays from there; YouTube opens at the second; Facebook has no such address. */
internal fun targetOf(clip: ClipView, hasTimes: Boolean): LineTarget = when {
    !hasTimes -> LineTarget.NOTHING
    clip.video != null || clip.audio != null -> LineTarget.STORED_COPY
    clip.row.platform == Platform.YOUTUBE -> LineTarget.YOUTUBE
    else -> LineTarget.NOTHING
}

/** [line] if there is one, else the last line that has begun at [atMs]. */
internal fun startLine(lines: List<Segment>, line: Int?, atMs: Long?): Int = when {
    lines.isEmpty() -> 0
    line != null -> line.coerceIn(lines.indices)
    atMs != null -> lines.indexOfLast { it.startMs in 0..atMs }.coerceAtLeast(0)
    else -> 0
}
