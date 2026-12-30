package app.cliptiffin.files

import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.JobType
import app.cliptiffin.core.WatchState
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import app.cliptiffin.watch.WatchEvent
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CleanupTest {
    private val day = 24 * 3_600_000L

    private suspend fun Rig.watchedFile(n: Int): Long = file(clip(n, state = WatchState.WATCHED))
    private suspend fun Rig.left(): Int = media.files().first().size
    private suspend fun Rig.saved() = settings.settings.first()

    @Test
    fun `TC-CLN-8 nothing qualifies, so the rule starts from now`() = rigTest { rig ->
        rig.watchedFile(1)
        assertThat(rig.cleanup.alreadyQualify()).isEmpty()
        rig.cleanup.switchOn(alsoOlder = false)
        assertThat(rig.saved().cleanupRule).isEqualTo(CleanupRule.DAYS_7)
        assertThat(rig.saved().cleanupEnabledAt).isEqualTo(rig.clock.now())
        assertThat(rig.saved().cleanupOffered).isTrue()
        assertThat(rig.daily.isOn).isTrue()
    }

    @Test
    fun `TC-CLN-8 only from now on leaves what was watched before for ever`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.clock.advanceBy(8 * day)
        assertThat(rig.cleanup.alreadyQualify()).hasSize(1)
        rig.cleanup.switchOn(alsoOlder = false)
        rig.watchedFile(2)
        repeat(9) { rig.clock.advanceBy(day); rig.cleanup.run() }
        assertThat(rig.media.files().first().map { it.clipTitle }).containsExactly("Clip 1")
    }

    @Test
    fun `TC-CLN-8 remove them too`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.clock.advanceBy(8 * day)
        rig.cleanup.switchOn(alsoOlder = true)
        assertThat(rig.left()).isEqualTo(1)                             // nothing goes in the moment of the tap
        rig.clock.advanceBy(day)
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(0)
        assertThat(rig.gallery.files).isEmpty()
    }

    @Test
    fun `TC-CLN-1 off means off, also for a run that was planned already`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.clock.advanceBy(8 * day)
        rig.cleanup.switchOn(alsoOlder = true)
        rig.cleanup.switchOff()
        assertThat(rig.daily.isOn).isFalse()
        rig.daily.start()
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(1)
        assertThat(rig.daily.isOn).isFalse()
    }

    @Test
    fun `TC-CLN-6 a clock set ahead for a day removes nothing, and neither does setting it right`() = rigTest { rig ->
        rig.cleanup.switchOn(alsoOlder = true)
        rig.clock.advanceBy(day)
        rig.watchedFile(1)
        rig.cleanup.run()
        rig.clock.advanceBy(365 * day)
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(1)
        rig.clock.advanceBy(-365 * day + 60_000)
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(1)
        repeat(6) { rig.clock.advanceBy(day); rig.cleanup.run() }
        assertThat(rig.left()).isEqualTo(1)
        rig.clock.advanceBy(day)
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(0)
    }

    @Test
    fun `TC-CLN-6 the clock falls back to 1970`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.cleanup.switchOn(alsoOlder = true)
        rig.clock.advanceBy(-rig.clock.now())
        repeat(20) { rig.clock.advanceBy(day); rig.cleanup.run() }
        assertThat(rig.left()).isEqualTo(1)
    }

    @Test
    fun `a phone too full to store the settings is still cleaned up`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.cleanup.switchOn(alsoOlder = true)
        repeat(7) { rig.clock.advanceBy(day); if (it < 6) rig.cleanup.run() }
        rig.settingsFull = true
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(0)
    }

    @Test
    fun `a full phone that the run gives room stores the date of the run`() = rigTest { rig ->
        rig.watchedFile(1)
        rig.cleanup.switchOn(alsoOlder = true)
        repeat(6) { rig.clock.advanceBy(day); rig.cleanup.run() }
        rig.clock.advanceBy(day)
        // The write before the run fails; the file's removal frees room, so the write after it goes through.
        rig.settingsFull = true
        rig.gallery.beforeDelete = { rig.settingsFull = false }
        rig.cleanup.run()
        assertThat(rig.left()).isEqualTo(0)
        assertThat(rig.saved().cleanupLastRunAt).isEqualTo(rig.clock.now())
    }

    @Test
    fun `what the owner does while a run deletes counts for the files that are still there`() = rigTest { rig ->
        val ids = (1..3).map { rig.clip(it, state = WatchState.WATCHED) }
        ids.forEachIndexed { index, id -> rig.file(id, bytes = 5_000L - index) }          // largest first: the run's order
        rig.clock.advanceBy(8 * day)
        rig.cleanup.switchOn(alsoOlder = true)
        rig.clock.advanceBy(day)
        // While the first file is being deleted.
        rig.gallery.beforeDelete = {
            rig.gallery.beforeDelete = {}
            rig.clips.watch(listOf(ids[1]), WatchEvent.SET_NOT_WATCHED)
            rig.jobs.enqueue(ids[2], JobType.TRANSCRIPT)
        }
        rig.cleanup.run()
        assertThat(rig.media.files().first().map { it.clipId }).containsExactly(ids[1], ids[2]).inOrder()
        assertThat(rig.gallery.files).hasSize(2)
    }
}
