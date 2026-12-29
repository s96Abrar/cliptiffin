package app.cliptiffin.watch

import app.cliptiffin.core.WatchState

/** Something that happened to a clip that can change its watching status. TRD section 9A. */
enum class WatchEvent { OPENED_IN_APP, OPENED_OUTSIDE, FINISHED, SET_NOT_WATCHED, SET_WATCHING, SET_WATCHED }

/** The clip was opened in YouTube or Facebook; the app will ask later whether it was finished. */
data class PendingFinish(val clipId: Long, val openedAt: Long)

fun nextWatchState(current: WatchState, event: WatchEvent): WatchState = when (event) {
    WatchEvent.OPENED_IN_APP, WatchEvent.OPENED_OUTSIDE ->
        if (current == WatchState.NOT_WATCHED) WatchState.WATCHING else current
    WatchEvent.FINISHED, WatchEvent.SET_WATCHED -> WatchState.WATCHED
    WatchEvent.SET_NOT_WATCHED -> WatchState.NOT_WATCHED
    WatchEvent.SET_WATCHING -> WatchState.WATCHING
}

/** The Finished card is asked for 20 seconds to 7 days after the link was opened. */
fun shouldAskFinished(pending: PendingFinish?, now: Long): Boolean {
    if (pending == null) return false
    return now - pending.openedAt in 20_000L..604_800_000L
}
