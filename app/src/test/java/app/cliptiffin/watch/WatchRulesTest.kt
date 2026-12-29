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

    @Test
    fun `TC-PLY-3 past 90 percent, not at it`() {
        assertThat(isPastNinety(90_000, 100_000)).isFalse()
        assertThat(isPastNinety(90_001, 100_000)).isTrue()
        assertThat(isPastNinety(5_000, 0)).isFalse()
        assertThat(isPastNinety(5_000, Long.MIN_VALUE + 1)).isFalse()   // the player's way to say "not known yet"
    }

    @Test
    fun `TC-PLY-1 the place to keep`() {
        assertThat(placeToKeep(999, 100_000)).isEqualTo(0)
        assertThat(placeToKeep(1_000, 100_000)).isEqualTo(1_000)
        assertThat(placeToKeep(96_999, 100_000)).isEqualTo(96_999)
        assertThat(placeToKeep(97_000, 100_000)).isEqualTo(0)
        assertThat(placeToKeep(97_000, Long.MIN_VALUE + 1)).isEqualTo(97_000)
    }
}
