package app.cliptiffin.ui.transcript

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.transcript.Segment
import app.cliptiffin.transcript.TranscriptImporter
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AddTextProblem { EMPTY, BAD_FILE }

/** [askReplace]: the dialog "Replace the text?" is open. */
data class AddTextUiState(val reading: Boolean = false, val problem: AddTextProblem? = null, val askReplace: Boolean = false)

/** "Add text" in S-12: what the owner pasted, typed, or picked as a file. The old text stays until the new one is known to be good. */
class AddTextViewModel(
    private val asked: Long,
    private val transcripts: TranscriptRepository,
    private val jobs: JobRepository,
    private val files: ContentResolver,
    private val messages: Messages,
    private val moved: MovedClips,
    private val dispatchers: AppDispatchers,
    private val appScope: CoroutineScope,
) : ViewModel() {
    /** Here and not in the saved state: a pasted text can be larger than Android lets an app remember, and that is a crash. */
    val field = TextFieldState()

    private val shown = MutableStateFlow(AddTextUiState())
    val state: StateFlow<AddTextUiState> = shown.asStateFlow()

    private var waiting: List<Segment>? = null
    private val clipId get() = moved.current(asked)

    /** Replaces what is in the field. A text over the limit isn't cut: half a text would look like a whole one. */
    fun paste(text: String) {
        if (text.length > MOST_TYPED) {
            shown.value = AddTextUiState(problem = AddTextProblem.BAD_FILE)
        } else {
            field.setTextAndPlaceCursorAtEnd(text)
            edited()
        }
    }

    fun edited() = shown.update { it.copy(problem = null) }

    fun save(onSaved: () -> Unit) {
        val text = field.text.toString()
        if (text.isBlank()) shown.value = AddTextUiState(problem = AddTextProblem.EMPTY) else take(onSaved) { TranscriptImporter.parse(text, null) }
    }

    /** [from] is an address that Android's file picker gave out. [name] is what that file is called, or null. */
    fun pick(from: Uri, name: String?, onSaved: () -> Unit) = take(onSaved) {
        files.openInputStream(from)?.use { input: InputStream -> TranscriptImporter.read(input, name) }
    }

    fun answerReplace(yes: Boolean, onSaved: () -> Unit) {
        val lines = waiting
        waiting = null
        shown.value = AddTextUiState()
        if (yes && lines != null) store(lines, onSaved)
    }

    private fun take(onSaved: () -> Unit, read: () -> Outcome<List<Segment>>?) {
        if (shown.value.reading) return
        shown.value = AddTextUiState(reading = true)
        viewModelScope.launch {
            val answer = withContext(dispatchers.io) {
                try {
                    read()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null                                                // the other app's words are never shown or logged
                }
            }
            val lines = (answer as? Outcome.Ok)?.value
            if (lines == null) {
                shown.value = AddTextUiState(problem = AddTextProblem.BAD_FILE)
            } else if (transcripts.transcript(clipId).first() != null) {
                waiting = lines
                shown.value = AddTextUiState(askReplace = true)
            } else {
                shown.value = AddTextUiState()
                store(lines, onSaved)
            }
        }
    }

    private fun store(lines: List<Segment>, onSaved: () -> Unit) {
        val clip = clipId
        appScope.launch {
            // First the text, then the job: one that ends in between finds a text and leaves it alone.
            transcripts.replace(clip, null, TranscriptSource.IMPORTED, lines)
            val job = jobs.observe().first().firstOrNull { it.clipId == clip && it.type == JobType.TRANSCRIPT }
            when (job?.state) {
                JobState.QUEUED, JobState.RUNNING -> jobs.cancel(job.jobId)
                JobState.FAILED -> jobs.dismiss(job.jobId)
                else -> Unit
            }
            messages.show(Words.text(R.string.snack_text_saved))
        }
        onSaved()
    }

    companion object {
        /** More than ten hours of speech. A field with more than this can't be typed in any more; a file can hold 2 MB. */
        const val MOST_TYPED = 200_000
    }
}
