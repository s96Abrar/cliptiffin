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

/** This much really played in the app counts as having started the clip. */
const val STARTED_AFTER_MS = 5_000L

/** Played past 90 % counts as watched. */
fun isPastNinety(positionMs: Long, durationMs: Long): Boolean = durationMs > 0 && positionMs * 10 > durationMs * 9

/**
 * The place to go on from next time. 0 is the beginning: nothing worth keeping yet, or the clip is over but for its last
 * [LAST_MS]. A clip left at 95 % keeps its place, because in a long one that is still several minutes.
 */
fun placeToKeep(positionMs: Long, durationMs: Long): Long = when {
    positionMs < FIRST_MS -> 0
    durationMs > 0 && durationMs - positionMs <= LAST_MS -> 0
    else -> positionMs
}

private const val FIRST_MS = 1_000L
private const val LAST_MS = 3_000L
