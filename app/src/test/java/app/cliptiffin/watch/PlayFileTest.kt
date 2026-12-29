package app.cliptiffin.watch

import android.content.Intent
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.WatchState
import app.cliptiffin.share.startSafely
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.jobTypes
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PlayFileTest {
    private val started = mutableListOf<Intent>()

    private suspend fun Rig.play(id: Long, soundOnly: Boolean = false) = playFile().play(id, soundOnly) { started += it; true }
    private suspend fun Rig.row(id: Long) = clips.clip(id).first()!!.row
    private suspend fun Rig.question() = settings.settings.first().pendingFinish
    private suspend fun Rig.said() = messages.current.first { it != null }!!

    @Test
    fun `TC-PLY-1 the video, or the sound when that was asked for or is all there is`() = rigTest { rig ->
        val both = rig.clip(1)
        rig.file(both)
        rig.file(both, MediaKind.AUDIO)
        val sound = rig.clip(2)
        rig.file(sound, MediaKind.AUDIO)
        rig.play(both)
        rig.play(both, soundOnly = true)
        rig.play(sound)
        assertThat(started.map { it.data.toString() })
            .containsExactly("content://fake/$both-VIDEO", "content://fake/$both-AUDIO", "content://fake/$sound-AUDIO").inOrder()
    }

    @Test
    fun `TC-PLY-4 Watching, asked about on return, and counted as used`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        rig.clock.advanceBy(7_000_000)
        rig.play(id)
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.WATCHING)
        assertThat(rig.db.media().allOfClip(id).single().lastUsedAt).isEqualTo(rig.clock.now())
        assertThat(rig.finished.clipToAsk.first()).isNull()             // never while the app is looked at
        rig.clock.advanceBy(60_000)
        rig.finished.appIsInFront()
        assertThat(rig.finished.clipToAsk.first()).isEqualTo(id)
    }

    @Test
    fun `TC-PLY-4 a watched clip stays Watched and is not asked about`() = rigTest { rig ->
        val id = rig.clip(1, state = WatchState.WATCHED)
        rig.file(id)
        rig.play(id)
        assertThat(started).hasSize(1)
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.WATCHED)
        assertThat(rig.question()).isNull()
    }

    @Test
    fun `TC-PLY-2 no app can play it - says so, and the clip is as before`() = rigTest { rig ->
        val id = rig.clip(1, openedAt = 5)
        rig.file(id)
        // Android as it is when nothing takes the file.
        shadowOf(rig.context as android.app.Application).checkActivities(true)
        rig.playFile().play(id, soundOnly = false, rig.context::startSafely)
        assertThat(rig.said().words).containsExactly(Words.text(R.string.play_no_app))
        assertThat(rig.said().action).isNull()
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.NOT_WATCHED)
        assertThat(rig.clips.lastOpened(id)).isEqualTo(5)
        assertThat(rig.question()).isNull()
        assertThat(rig.db.media().allOfClip(id).single().lastUsedAt).isEqualTo(0)
    }

    @Test
    fun `TC-PLY-3 the file is gone - forgotten, said, and Get it again queues the same kind`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.AUDIO)
        rig.gallery.files.clear()
        rig.play(id)
        assertThat(started).isEmpty()
        assertThat(rig.said().words).containsExactly(Words.text(R.string.file_gone))
        assertThat(rig.said().action).isEqualTo(R.string.file_get_again)
        assertThat(rig.db.media().allOfClip(id)).isEmpty()
        assertThat(rig.row(id).watchState).isEqualTo(WatchState.NOT_WATCHED)
        assertThat(rig.question()).isNull()
        rig.messages.tapped(rig.said())
        until { rig.jobTypes() == listOf(JobType.AUDIO) }
    }

    /** The app can't look inside: the player says what is wrong with it, and nothing is removed here. */
    @Test
    fun `TC-PLY-3 a damaged file is handed over and kept`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.privateFile(id).writeBytes(ByteArray(100) { it.toByte() })
        rig.play(id)
        assertThat(started).hasSize(1)
        assertThat(rig.db.media().allOfClip(id)).hasSize(1)
    }
}
