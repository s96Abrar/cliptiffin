package app.cliptiffin.ui.storage

import app.cliptiffin.R
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.WatchState
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.ready
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.components.Message
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StorageViewModelTest {
    private val day = 24 * 3_600_000L
    private val size: (Long) -> String = { "$it B" }

    private suspend fun StorageViewModel.known(until: (StorageUiState) -> Boolean = { true }) = state.first { it.files != null && it.usage != null && until(it) }
    private suspend fun Rig.message(id: Int): Message = messages.current.first { it?.words?.first()?.id == id }!!

    @Test
    fun `TC-SET-3 the figures match the files, largest first`() = rigTest { rig ->
        val one = rig.clip(1, state = WatchState.WATCHED)
        val two = rig.clip(2, state = WatchState.WATCHED)
        rig.file(one, bytes = 100)
        rig.file(one, MediaKind.AUDIO, bytes = 20)
        rig.file(two, bytes = 3_000, protected = true)
        rig.file(rig.clip(3), bytes = 500)
        val state = rig.storagePage().known()
        assertThat(state.usage!!.videoBytes to state.usage.audioBytes).isEqualTo(3_600L to 20L)
        assertThat(state.files!!.map { it.sizeBytes }).containsExactly(3_000L, 500L, 100L, 20L).inOrder()
        // The button: one clip, two files. The protected one isn't counted.
        assertThat(Triple(state.watchedClips, state.watchedFiles, state.watchedBytes)).isEqualTo(Triple(1, 2, 120L))
    }

    @Test
    fun `TC-SET-3 the text has a size, and goes with its clip`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.transcripts.replace(id, "en", TranscriptSource.CAPTIONS, listOf(Segment(0, 1_000, "ten bytes!"), Segment(1_000, 2_000, "ten bytes!")))
        val page = rig.storagePage()
        assertThat(page.known { it.textBytes > 0 }.textBytes).isEqualTo(2 * (3 * 10 + 40))
        rig.clips.delete(listOf(id))
        page.known { it.textBytes == 0L }
    }

    @Test
    fun `TC-SET-3 a clip deleted a moment ago takes its size out of the total too`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, bytes = 2_000_000_000)
        val page = rig.storagePage()
        assertThat(page.known().usage!!.videoBytes).isEqualTo(2_000_000_000)
        rig.clips.delete(listOf(id))
        // Undo is still on the screen: the list is empty, and there is no size to name beside it.
        val state = page.known { it.files!!.isEmpty() && it.usage!!.videoBytes == 0L }
        assertThat(state.usage!!.audioBytes).isEqualTo(0)
    }

    @Test
    fun `TC-CLN-2 the button removes what is watched, and Undo brings it back`() = rigTest { rig ->
        rig.file(rig.clip(1, state = WatchState.WATCHED), bytes = 100)
        rig.file(rig.clip(2, state = WatchState.WATCHED), bytes = 200)
        rig.file(rig.clip(3, state = WatchState.WATCHED), bytes = 400, protected = true)
        val page = rig.storagePage()
        page.known()
        page.removeWatched(size)
        val said = rig.message(R.string.snack_removed_many)
        assertThat(said.words).containsExactly(Words.text(R.string.snack_removed_many, "300 B"))
        assertThat(page.known { it.files!!.size == 1 }.watchedFiles).isEqualTo(0)
        rig.messages.tapped(said)
        assertThat(page.known { it.files!!.size == 3 }.watchedBytes).isEqualTo(300)
        assertThat(rig.gallery.calls).isEmpty()
    }

    @Test
    fun `a job that starts while the dialog is open keeps its files`() = rigTest { rig ->
        val id = rig.clip(1, state = WatchState.WATCHED)
        rig.file(id)
        val page = rig.storagePage()
        assertThat(page.known().watchedFiles).isEqualTo(1)
        rig.jobs.enqueue(id, JobType.TRANSCRIPT)
        page.removeWatched(size)
        assertThat(page.known { it.watchedFiles == 0 }.files).hasSize(1)
        assertThat(rig.messages.current.value).isNull()
    }

    @Test
    fun `TC-CLN-7 protect on S-14 and on S-03`() = rigTest { rig ->
        val id = rig.clip(1, state = WatchState.WATCHED)
        rig.file(id)
        rig.file(id, MediaKind.AUDIO)
        val page = rig.storagePage()
        val video = page.known().files!!.first { it.kind == MediaKind.VIDEO }
        page.protect(video, on = true)
        rig.message(R.string.snack_protected)
        assertThat(page.known { it.files!!.any { file -> file.isProtected } }.files!!.filter { it.isProtected }).containsExactly(video.copy(isProtected = true))
        rig.clipPage(id).protect(true)
        page.known { it.files!!.all { file -> file.isProtected } }
        assertThat(page.known { it.watchedFiles == 0 }.files).hasSize(2)
        rig.clipPage(id).protect(false)
        rig.message(R.string.snack_unprotected)
        page.known { it.files!!.none { file -> file.isProtected } }
    }

    @Test
    fun `TC-CLN-3 S-14 shows what couldn't be removed, and tries again`() = rigTest { rig ->
        val file = rig.file(rig.clip(1))
        val uri = rig.db.media().uriOf(file)!!
        rig.gallery.stuck += uri
        val page = rig.storagePage()
        page.remove(page.known().files!!.single(), size)
        until { rig.db.media().uriOfHidden(file) != null }
        rig.clock.advanceBy(11_000)
        until { rig.later.advanceTimeBy(11_000); rig.gallery.calls.isNotEmpty() }
        assertThat(page.state.first { it.failed != null }.failed).isEqualTo(ErrorCode.DELETE_FAILED)
        assertThat(page.known().files).hasSize(1)
        rig.gallery.stuck.clear()
        page.tryAgain()
        assertThat(page.known { it.files!!.isEmpty() }.failed).isNull()
    }

    @Test
    fun `on a full phone removing works at once, without Undo`() = rigTest { rig ->
        val id = rig.clip(1, state = WatchState.WATCHED)
        rig.file(id, bytes = 100)
        rig.file(id, MediaKind.AUDIO, bytes = 20)
        val page = rig.storagePage()
        val files = page.known().files!!
        rig.fillPhone("UPDATE ON media_file")
        page.remove(files.first(), size)
        val said = rig.message(R.string.snack_removed)
        assertThat(said.words.single().word to said.action).isEqualTo("100 B" to null)
        assertThat(page.known { it.files!!.size == 1 }.usage!!.audioBytes).isEqualTo(20)
        page.removeWatched(size)
        assertThat(rig.message(R.string.snack_removed_many).action).isNull()
        page.known { it.files!!.isEmpty() }
        assertThat(rig.gallery.files).isEmpty()
    }

    @Test
    fun `TC-CLN-8 the switch asks when files already qualify`() = rigTest { rig ->
        val old = rig.clip(1, state = WatchState.WATCHED)
        rig.file(old, bytes = 100)
        rig.clock.advanceBy(8 * day)
        val page = rig.storagePage()
        page.automatic.turnOn()
        assertThat(page.automatic.question.first { it != null }).isEqualTo(CleanupQuestion(1, 100))
        assertThat(page.known().rule).isEqualTo(CleanupRule.OFF)
        page.automatic.answer(null)
        assertThat(page.automatic.question.value).isNull()
        assertThat(page.known().rule).isEqualTo(CleanupRule.OFF)

        page.automatic.turnOn()
        page.automatic.question.first { it != null }
        page.automatic.answer(true)
        page.known { it.rule == CleanupRule.DAYS_7 }
        assertThat(rig.settings.settings.first().cleanupEnabledAt).isEqualTo(0)
        until { rig.daily.isOn }

        page.automatic.turnOff()
        page.known { it.rule == CleanupRule.OFF }
        until { !rig.daily.isOn }
        page.automatic.turnOn()
        page.automatic.question.first { it != null }
        page.automatic.answer(false)
        page.known { it.rule == CleanupRule.DAYS_7 }
        assertThat(rig.settings.settings.first().cleanupEnabledAt).isEqualTo(rig.clock.now())
    }

    @Test
    fun `TC-CLN-8 the library offers it once, after a clip with a file is Watched`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.clip(2, state = WatchState.WATCHED)                         // nothing stored: no reason to ask
        rig.file(id)
        val library = rig.library()
        assertThat(library.ready { it.rows.isNotEmpty() }.offerCleanup).isFalse()
        library.setWatched(listOf(id))
        library.ready { it.offerCleanup }
        library.answerOffer(yes = false)
        library.ready { !it.offerCleanup }
        assertThat(rig.settings.settings.first().cleanupRule).isEqualTo(CleanupRule.OFF)
        rig.file(rig.clip(3, state = WatchState.WATCHED))
        assertThat(rig.library().ready { it.counts.values.sum() > 0 }.offerCleanup).isFalse()
    }

    @Test
    fun `TC-CLN-8 turned on from the offer`() = rigTest { rig ->
        rig.file(rig.clip(1, state = WatchState.WATCHED))
        val library = rig.library()
        library.ready { it.offerCleanup }
        library.answerOffer(yes = true)
        until { rig.settings.settings.first().cleanupRule == CleanupRule.DAYS_7 }
        assertThat(library.ready { !it.offerCleanup }.offerCleanup).isFalse()
    }
}
