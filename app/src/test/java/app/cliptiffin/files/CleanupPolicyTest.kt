package app.cliptiffin.files

import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.WatchState
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CleanupPolicyTest {
    private val day = 24 * 3_600_000L
    private val now = 1_000 * day

    /** Watched and last used thirty days ago: the rule removes it. Each test changes one thing. */
    private fun file(
        id: Long = 1, isProtected: Boolean = false, usedAt: Long = now - 30 * day, state: WatchState = WatchState.WATCHED,
        watchedAt: Long? = now - 30 * day, hasActiveJob: Boolean = false,
    ) = StoredFile(id, id, 1_000, isProtected, usedAt, state, watchedAt, hasActiveJob)

    private fun removed(file: StoredFile, rule: CleanupRule = CleanupRule.DAYS_7, enabledAt: Long = 0, at: Long = now) =
        CleanupPolicy.removable(listOf(file), rule, enabledAt, at).isNotEmpty()

    @Test
    fun `TC-CLN-1 only the right files are chosen`() {
        assertThat(removed(file())).isTrue()
        assertThat(removed(file(), rule = CleanupRule.OFF)).isFalse()
        assertThat(removed(file(watchedAt = now - 6 * day))).isFalse()
        assertThat(removed(file(watchedAt = now - 8 * day))).isTrue()
        assertThat(removed(file(watchedAt = now - 7 * day))).isTrue()
        assertThat(removed(file(watchedAt = now - 7 * day + 1))).isFalse()
        assertThat(removed(file(isProtected = true))).isFalse()
        assertThat(removed(file(hasActiveJob = true))).isFalse()
        assertThat(removed(file(state = WatchState.NOT_WATCHED))).isFalse()
        assertThat(removed(file(state = WatchState.WATCHING))).isFalse()
        assertThat(removed(file(watchedAt = null))).isFalse()
        assertThat(removed(file(), enabledAt = now - 20 * day)).isFalse()
        assertThat(removed(file(), enabledAt = now - 30 * day)).isTrue()
    }

    @Test
    fun `TC-CLN-1 a file that is still used stays, however long ago the clip was watched`() {
        assertThat(removed(file(usedAt = now - 10 * 60_000L))).isFalse()
        assertThat(removed(file(usedAt = now - 2 * 3_600_000L))).isFalse()          // watched again over some evenings
        assertThat(removed(file(usedAt = now - 6 * day))).isFalse()
        assertThat(removed(file(usedAt = now - 7 * day))).isTrue()
    }

    @Test
    fun `TC-CLN-6 a time in the future says nothing about the age`() {
        assertThat(removed(file(watchedAt = now + day))).isFalse()
        assertThat(removed(file(usedAt = now + day))).isFalse()
        // The clock went back to 1970: everything was watched in the future.
        assertThat(removed(file(), at = 0)).isFalse()
    }

    @Test
    fun `TC-CLN-6 a run after a jump of the clock removes nothing`() {
        assertThat(CleanupPolicy.clockIsSteady(0, now)).isTrue()
        assertThat(CleanupPolicy.clockIsSteady(now, now)).isTrue()
        assertThat(CleanupPolicy.clockIsSteady(now - day, now)).isTrue()
        assertThat(CleanupPolicy.clockIsSteady(now - 3 * day, now)).isTrue()
        assertThat(CleanupPolicy.clockIsSteady(now - 4 * day, now)).isFalse()
        assertThat(CleanupPolicy.clockIsSteady(now + 1, now)).isFalse()
    }

    @Test
    fun `TC-CLN-2 the button takes every watched file but not what is protected or busy`() {
        val files = listOf(
            file(1, usedAt = now, watchedAt = now), file(2, isProtected = true), file(3, hasActiveJob = true),
            file(4, state = WatchState.WATCHING), file(5, watchedAt = now + day), file(6, state = WatchState.NOT_WATCHED),
        )
        assertThat(CleanupPolicy.removableByHand(files).map { it.mediaId }).containsExactly(1L, 5L).inOrder()
    }
}
