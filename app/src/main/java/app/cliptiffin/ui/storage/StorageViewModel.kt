package app.cliptiffin.ui.storage

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.StoredFileRow
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.files.Cleanup
import app.cliptiffin.files.CleanupPolicy
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.files.StoredFile
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * S-14. [usage] and [files] are null until they are known; [files] has the largest first. The three watched figures are for the
 * button: from how many clips it removes how many files, and what that frees. Hide the button when [watchedFiles] is 0.
 */
data class StorageUiState(
    val usage: StorageUsage? = null,
    val files: List<StoredFileRow>? = null,
    val rule: CleanupRule = CleanupRule.OFF,
    val watchedClips: Int = 0,
    val watchedFiles: Int = 0,
    val watchedBytes: Long = 0,
    val failed: ErrorCode? = null,
    /** About what the texts take. They are in the library, not in files, so [usage] and [files] don't have them. */
    val textBytes: Long = 0,
)

class StorageViewModel(
    private val media: MediaRepository,
    transcripts: TranscriptRepository,
    settings: SettingsRepository,
    cleanup: Cleanup,
    private val deleted: DeletedClips,
    private val messages: Messages,
    /** The app's own scope: what the owner asked for is done also when the screen is gone. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    val automatic = CleanupSwitch(cleanup, appScope)

    val state: StateFlow<StorageUiState> = combine(
        media.usage().map<StorageUsage, StorageUsage?> { it }.onStart { emit(null) },
        media.files().map<List<StoredFileRow>, List<StoredFileRow>?> { it }.onStart { emit(null) },
        settings.settings.map { it.cleanupRule },
        deleted.notRemoved,
        // Reads every line, which takes a moment in a large library. The page doesn't wait for it.
        transcripts.bytes().onStart { emit(0) },
    ) { usage, files, rule, stuck, text ->
        val watched = CleanupPolicy.removableByHand(files.orEmpty().map(::plain))
        StorageUiState(
            usage, files, rule,
            watchedClips = watched.distinctBy { it.clipId }.size, watchedFiles = watched.size, watchedBytes = watched.sumOf { it.sizeBytes },
            // Only while one of them is still in the list: it may have been deleted in the gallery since.
            failed = ErrorCode.DELETE_FAILED.takeIf { files.orEmpty().any { it.mediaId in stuck } },
            textBytes = text,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageUiState())

    /** "Remove file". A protected one asks first (`dlg_protected_*`); that is up to the screen. [size] makes the words "188 MB". */
    fun remove(file: StoredFileRow, size: (Long) -> String) {
        appScope.launch {
            removeFiles(deleted, media, messages, R.string.snack_removed, size) { all -> all.filter { it.mediaId == file.mediaId } }
        }
    }

    fun protect(file: StoredFileRow, on: Boolean) {
        appScope.launch {
            media.setProtected(file.mediaId, on)
            messages.show(Words.text(if (on) R.string.snack_protected else R.string.snack_unprotected))
        }
    }

    /** After `dlg_bulk_*`. Takes what is watched, not protected and not needed by a job in this moment, also if that is less than the dialog said. */
    fun removeWatched(size: (Long) -> String) {
        appScope.launch { removeFiles(deleted, media, messages, R.string.snack_removed_many, size, CleanupPolicy::removableByHand) }
    }

    /** "Try again" of the notice. */
    fun tryAgain() = deleted.tryAgain()

    private fun plain(row: StoredFileRow) =
        StoredFile(row.mediaId, row.clipId, row.sizeBytes, row.isProtected, lastUsedAt = 0, watchState = row.watchState, watchedAt = null, hasActiveJob = row.hasActiveJob)
}

/** Shared by S-14 and the clip's own page: "Removed 188 MB. The link is still here", with Undo unless the phone is too full for one. */
internal suspend fun removeFiles(
    deleted: DeletedClips, media: MediaRepository, messages: Messages, @StringRes said: Int, size: (Long) -> String, choose: (List<StoredFile>) -> List<StoredFile>,
) {
    val removed = deleted.remove(messages.undoMs, choose)
    if (removed.mediaIds.isEmpty()) return
    val words = Words.text(said, size(removed.bytes))
    if (removed.canUndo) messages.showUndo(words) { media.undoRemove(removed.mediaIds) } else messages.show(words)
}
