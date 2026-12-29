package app.cliptiffin.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.Outcome
import app.cliptiffin.data.ImportSummary
import app.cliptiffin.data.LibraryTransfer
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Grows into the full SettingsUiState of TRD section 5 in phase 9. */
data class LibraryFileUiState(val reading: Boolean = false, val badFile: Boolean = false)

class SettingsViewModel(
    private val transfer: LibraryTransfer,
    private val files: ContentResolver,
    private val messages: Messages,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
    /** The app's own scope: leaving Settings doesn't stop a file half-way. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val shown = MutableStateFlow(LibraryFileUiState())
    val libraryFile: StateFlow<LibraryFileUiState> = shown.asStateFlow()

    /** Always the same shape, whatever calendar and digits the phone uses. */
    fun suggestedName(): String = "cliptiffin-library-${Instant.ofEpochMilli(clock.now()).atZone(ZoneId.systemDefault()).toLocalDate()}.json"

    fun export(to: Uri) {
        appScope.launch {
            val written = carefully {
                // "wt": cuts off what is left of a longer file that is overwritten.
                files.openOutputStream(to, "wt")?.use { transfer.export(it) }
            }
            messages.show(if (written == null) Words.text(R.string.snack_export_failed) else Words.counted(R.plurals.snack_exported, written))
        }
    }

    fun import(from: Uri) {
        if (shown.value.reading) return
        shown.value = LibraryFileUiState(reading = true)
        appScope.launch {
            val answer = carefully { files.openInputStream(from)?.use { transfer.import(it) } }
            shown.value = LibraryFileUiState(badFile = answer !is Outcome.Ok)
            if (answer is Outcome.Ok) messages.show(*sentences(answer.value).toTypedArray())
        }
    }

    fun closeBadFile() = shown.update { it.copy(badFile = false) }

    /** Null when the other app's file couldn't be opened, read or written. Its message is never shown or logged. */
    private suspend fun <T> carefully(work: suspend () -> T?): T? = withContext(dispatchers.io) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun sentences(done: ImportSummary): List<Words> = buildList {
        if (done.added > 0) add(Words.counted(R.plurals.snack_imported, done.added))
        if (done.updated > 0) add(Words.counted(R.plurals.snack_import_updated, done.updated))
        if (isEmpty()) add(Words.text(R.string.import_nothing_new))
        if (done.skipped > 0) add(Words.counted(R.plurals.snack_import_skipped, done.skipped))
    }
}
