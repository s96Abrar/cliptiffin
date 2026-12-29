package app.cliptiffin.data

import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.WatchState

/** What saving a link did. TRD section 5. */
sealed interface SaveResult {
    data class Saved(val clipId: Long) : SaveResult                     // also when a deleted clip came back
    data class AlreadySaved(val clipId: Long, val watchState: WatchState) : SaveResult
    data class Rejected(val code: ErrorCode) : SaveResult
}
