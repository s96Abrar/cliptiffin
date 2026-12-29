package app.cliptiffin.watch

import app.cliptiffin.core.WatchState
import app.cliptiffin.core.WatchState.NOT_WATCHED
import app.cliptiffin.core.WatchState.WATCHED
import app.cliptiffin.core.WatchState.WATCHING
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class WatchRulesTest {
    @Test
    fun `TC-WCH-1 every state and event`() {
        // current state, event, next state (TRD section 9A)
        val table = listOf(
            Triple(NOT_WATCHED, WatchEvent.OPENED_IN_APP, WATCHING),
            Triple(WATCHING, WatchEvent.OPENED_IN_APP, WATCHING),
            Triple(WATCHED, WatchEvent.OPENED_IN_APP, WATCHED),
            Triple(NOT_WATCHED, WatchEvent.OPENED_OUTSIDE, WATCHING),
            Triple(WATCHING, WatchEvent.OPENED_OUTSIDE, WATCHING),
            Triple(WATCHED, WatchEvent.OPENED_OUTSIDE, WATCHED),
            Triple(NOT_WATCHED, WatchEvent.FINISHED, WATCHED),
            Triple(WATCHING, WatchEvent.FINISHED, WATCHED),
            Triple(WATCHED, WatchEvent.FINISHED, WATCHED),
            Triple(NOT_WATCHED, WatchEvent.SET_NOT_WATCHED, NOT_WATCHED),
            Triple(WATCHING, WatchEvent.SET_NOT_WATCHED, NOT_WATCHED),
            Triple(WATCHED, WatchEvent.SET_NOT_WATCHED, NOT_WATCHED),
            Triple(NOT_WATCHED, WatchEvent.SET_WATCHING, WATCHING),
            Triple(WATCHING, WatchEvent.SET_WATCHING, WATCHING),
            Triple(WATCHED, WatchEvent.SET_WATCHING, WATCHING),
            Triple(NOT_WATCHED, WatchEvent.SET_WATCHED, WATCHED),
            Triple(WATCHING, WatchEvent.SET_WATCHED, WATCHED),
            Triple(WATCHED, WatchEvent.SET_WATCHED, WATCHED),
        )
        assertThat(table).hasSize(18)
        for ((current, event, next) in table) {
            assertWithMessage("$current + $event").that(nextWatchState(current, event)).isEqualTo(next)
        }
    }

    @Test
    fun `TC-WCH-2 when to ask`() {
        val pending = PendingFinish(clipId = 1, openedAt = 0L)
        // Milliseconds since the link was opened: 19,999 no, 20,000 yes, 7 days yes, 7 days + 1 no, -1 no.
        assertThat(shouldAskFinished(null, 20_000L)).isFalse()
        assertThat(listOf(19_999L, 20_000L, 604_800_000L, 604_800_001L, -1L).map { shouldAskFinished(pending, it) })
            .containsExactly(false, true, true, false, false).inOrder()
    }
}
