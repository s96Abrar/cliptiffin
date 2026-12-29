package app.cliptiffin.ui.player

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.WatchState
import app.cliptiffin.fakes.FakePlayer
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.jobTypes
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import app.cliptiffin.watch.PendingFinish
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.setMain
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {
    private lateinit var time: TestCoroutineScheduler
    private fun settle() = time.runCurrent()

    /** A player only answers its own thread, so here what waits for Main goes on in the test's thread, and not where the database answered. */
    private fun playerTest(test: suspend (Rig) -> Unit) = rigTest { rig ->
        time = testScheduler
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        test(rig)
    }

    /** The screen's model, with players that stand still and a time that only [pass] moves. */
    private inner class Page(private val rig: Rig, clipId: Long, atMs: Long? = null, soundOnly: Boolean = false, saved: SavedStateHandle = SavedStateHandle()) {
        val players = mutableListOf<FakePlayer>()
        private val ticks = Channel<Unit>()
        private val store = ViewModelStore()
        val model = PlayerViewModel(
            clipId, atMs, soundOnly, rig.clips, rig.media, rig.jobs, rig.finished, rig.messages, rig.moved, saved,
            { FakePlayer().also { players += it } }, rig.appScope, { ticks.receive() },
        ).also { store.put("player", rig.page(it)) }

        suspend fun ready(): FakePlayer {
            model.start()
            model.state.first { it != PlayerUiState.Loading }
            return model.player.first { it != null } as FakePlayer
        }

        /** Time that is really played: the position moves with it. */
        suspend fun pass(ms: Long) = repeat((ms / PlayerViewModel.TICK_MS).toInt()) {
            players.last().at += PlayerViewModel.TICK_MS
            ticks.send(Unit)
        }.also { settle() }

        /** The screen is left for good. */
        fun leave() { model.stop(); store.clear() }
    }

    private suspend fun Rig.row(id: Long) = clips.clip(id).first()!!.row
    private suspend fun Rig.video(place: Long = 0, state: WatchState = WatchState.NOT_WATCHED): Long {
        val id = clip(1, state = state)
        file(id)
        clips.setPosition(id, place)
        return id
    }

    @Test
    fun `TC-PLY-1 goes on where the owner stopped, and saves every five seconds`() = playerTest { rig ->
        val id = rig.video(place = 20_000)
        val page = Page(rig, id)
        val player = page.ready()
        assertThat(player.item!!.localConfiguration!!.uri.toString()).isEqualTo("content://fake/$id-VIDEO")
        assertThat(player.currentPosition).isEqualTo(20_000)
        assertThat(player.playWhenReady).isTrue()
        page.pass(5_000)
        // Nothing was closed: this is what is left when Android kills the app now.
        until { rig.row(id).positionMs == 25_000L }
        page.pass(3_000)
        page.leave()
        until { rig.row(id).positionMs == 28_000L }
        assertThat(player.released).isTrue()
    }

    @Test
    fun `TC-PLY-1 covered and seen again - another player, paused, same place and speed`() = playerTest { rig ->
        val page = Page(rig, rig.video())
        page.ready()
        page.model.setSpeed(1.5f)
        page.pass(7_000)
        page.model.stop()
        assertThat(page.model.player.value).isNull()
        assertThat(page.players.single().released).isTrue()
        val second = page.ready()
        assertThat(page.players).hasSize(2)
        assertThat(second.currentPosition).isEqualTo(7_000)
        assertThat(second.playWhenReady).isFalse()
        assertThat(second.playbackParameters.speed).isEqualTo(1.5f)
        // Turning the phone asks again without a stop: the same player goes on.
        page.model.start()
        assertThat(page.players).hasSize(2)
    }

    @Test
    fun `a line of the text wins the first time, but not after Android stopped the app`() = playerTest { rig ->
        val id = rig.video(place = 20_000)
        val saved = SavedStateHandle()
        assertThat(Page(rig, id, atMs = 60_000, saved = saved).ready().currentPosition).isEqualTo(60_000)
        val again = Page(rig, id, atMs = 60_000, saved = saved).ready()
        assertThat(again.currentPosition).isEqualTo(20_000)
        assertThat(again.playWhenReady).isFalse()
    }

    @Test
    fun `TC-PLY-3 five seconds make it Watching, pauses and jumps don't count`() = playerTest { rig ->
        val id = rig.video()
        val page = Page(rig, id)
        val player = page.ready()
        page.pass(4_500)
        player.seekTo(50_000)
        player.pause()
        page.pass(5_000)
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.NOT_WATCHED)
        player.play()
        page.pass(500)
        until { rig.row(id).watchState == WatchState.WATCHING }
        assertThat(rig.clips.continueRow().first().map { it.id }).containsExactly(id)
    }

    @Test
    fun `TC-PLY-3 past 90 percent it is Watched, and leaving offers Undo`() = playerTest { rig ->
        val id = rig.video(place = 89_000, state = WatchState.WATCHING)
        rig.settings.update { it.copy(pendingFinish = PendingFinish(id, 0)) }
        val page = Page(rig, id)
        page.ready()
        page.pass(1_000)
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.WATCHING)
        page.pass(500)
        until { rig.row(id).watchState == WatchState.WATCHED }
        assertThat(rig.settings.settings.first().pendingFinish).isEqualTo(null as PendingFinish?)
        assertThat(rig.messages.current.value).isNull()                 // not over the video
        page.leave()
        val message = rig.messages.current.first { it != null }!!
        assertThat(message.words).containsExactly(Words.text(R.string.snack_marked_watched))
        rig.messages.tapped(message)
        until { rig.row(id).watchState == WatchState.WATCHING }
        assertThat(rig.row(id).positionMs).isEqualTo(90_500)
    }

    @Test
    fun `TC-PLY-3 a clip of a few seconds that ends between two looks is Watched`() = playerTest { rig ->
        val id = rig.video(state = WatchState.WATCHING)
        val page = Page(rig, id)
        page.ready().end()
        until { rig.row(id).watchState == WatchState.WATCHED }
        page.leave()
        assertThat(rig.messages.current.first { it != null }!!.words).containsExactly(Words.text(R.string.snack_marked_watched))
    }

    @Test
    fun `TC-PLY-3 dragged to the end is not Watched`() = playerTest { rig ->
        val id = rig.video(state = WatchState.WATCHING)
        val page = Page(rig, id)
        val player = page.ready()
        page.pass(1_000)
        player.seekTo(99_999)
        settle()
        player.end()
        until { rig.row(id).positionMs == 0L }
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.WATCHING)
        // Played again from the beginning, with nothing dragged: now it counts.
        player.seekTo(0)
        player.play()
        page.pass(1_000)
        player.end()
        until { rig.row(id).watchState == WatchState.WATCHED }
    }

    @Test
    fun `TC-WCH-1 a watched clip stays Watched and nothing is said`() = playerTest { rig ->
        val id = rig.video(place = 88_000, state = WatchState.WATCHED)
        val page = Page(rig, id)
        page.ready()
        page.pass(6_000)
        page.leave()
        until { rig.row(id).positionMs == 94_000L }
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.WATCHED)
        assertThat(rig.messages.current.value).isNull()
    }

    @Test
    fun `at the end the next time starts at the beginning`() = playerTest { rig ->
        val id = rig.video(place = 50_000)
        val page = Page(rig, id)
        page.ready().end()
        until { rig.row(id).positionMs == 0L }
        page.leave()
        assertThat(Page(rig, id).ready().currentPosition).isEqualTo(0)
    }

    @Test
    fun `playing counts as used, for the clean-up`() = playerTest { rig ->
        rig.clock.advanceBy(7_000_000)
        val id = rig.video()
        Page(rig, id).ready()
        until { rig.db.media().allOfClip(id).single().lastUsedAt == rig.clock.now() }
    }

    @Test
    fun `TC-PLY-2 the file is gone - it is forgotten, and Get it again asks for the same kind`() = playerTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.AUDIO)
        rig.gallery.files.clear()
        val page = Page(rig, id)
        page.model.start()
        assertThat(page.model.state.first { it != PlayerUiState.Loading }).isInstanceOf(PlayerUiState.FileGone::class.java)
        assertThat(rig.db.media().allOfClip(id)).isEmpty()
        assertThat(page.players).isEmpty()
        page.model.getAgain()
        until { rig.jobTypes() == listOf(JobType.AUDIO) }
    }

    @Test
    fun `TC-PLY-2 a damaged file, and one that is deleted while it plays`() = playerTest { rig ->
        val id = rig.video()
        val damaged = Page(rig, id)
        damaged.ready().fail()
        assertThat(damaged.model.state.first { it !is PlayerUiState.Ready }).isInstanceOf(PlayerUiState.CantPlay::class.java)
        assertThat(damaged.model.player.value).isNull()
        assertThat(damaged.players.single().released).isTrue()
        damaged.model.start()                                           // seen again: it says the same and doesn't try once more
        assertThat(damaged.players).hasSize(1)
        assertThat(rig.db.media().allOfClip(id)).hasSize(1)

        val deleted = Page(rig, id)
        val player = deleted.ready()
        rig.gallery.files.clear()
        player.fail()
        assertThat(deleted.model.state.first { it !is PlayerUiState.Ready }).isInstanceOf(PlayerUiState.FileGone::class.java)
        assertThat(rig.db.media().allOfClip(id)).isEmpty()
    }

    @Test
    fun `the video first, the sound when asked for, and a deleted clip closes the screen`() = playerTest { rig ->
        val id = rig.video()
        rig.file(id, MediaKind.AUDIO)
        assertThat(Page(rig, id).apply { ready() }.model.state.value).isEqualTo(PlayerUiState.Ready(rig.row(id), isVideo = true, hasTranscript = false))
        val sound = Page(rig, id, soundOnly = true)
        assertThat(sound.ready().item!!.localConfiguration!!.uri.toString()).endsWith("AUDIO")
        assertThat((sound.model.state.value as PlayerUiState.Ready).isVideo).isFalse()
        val none = Page(rig, 99)
        none.model.start()
        assertThat(none.model.state.first { it != PlayerUiState.Loading }).isEqualTo(PlayerUiState.Gone)
    }
}
