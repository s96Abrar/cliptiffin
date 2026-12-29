package app.cliptiffin.data

import app.cliptiffin.core.MediaKind
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.ready
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DeletedClipsTest {

    /** Moves both clocks: the one that says how old a deletion is, and the one the clean-up waits for. */
    private fun Rig.pass(ms: Long) {
        clock.advanceBy(ms)
        later.advanceTimeBy(ms)
        later.runCurrent()
    }

    @Test
    fun `TC-DEL-1 undo within ten seconds brings everything back`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.VIDEO, 700)
        val page = rig.clipPage(id)
        var left = false
        page.delete { left = true }
        page.question.first { it != null }
        page.answerDelete(true) { left = true }
        rig.library().ready { it.rows.isEmpty() }
        assertThat(left).isTrue()
        rig.pass(9_000)
        rig.messages.tapped(rig.messages.current.first { it != null }!!)
        rig.clips.clip(id).first { it != null }
        rig.pass(60_000)
        assertThat(rig.clips.clip(id).first()!!.video!!.sizeBytes).isEqualTo(700)
        assertThat(rig.gallery.files).hasSize(1)
    }

    @Test
    fun `after ten seconds the clip and its files are gone`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        val page = rig.clipPage(id)
        page.delete {}
        page.question.first { it != null }
        page.answerDelete(true) {}
        rig.messages.current.first { it != null }
        // The wait may begin a moment after the message shows, on another thread. So the clock is moved until it ends.
        until { rig.pass(11_000); rig.db.clips().byId(id) == null }
        until { rig.db.trash().all().isEmpty() }
        assertThat(rig.gallery.files).isEmpty()
    }

    @Test
    fun `the app was stopped before the ten seconds were over`() = rigTest { rig ->
        val old = rig.clip(1)
        rig.clips.delete(listOf(old))
        rig.clock.advanceBy(3_000)
        val young = rig.clip(2)
        rig.clips.delete(listOf(young))
        rig.clock.advanceBy(8_000)
        rig.deleted.atStart(10_000)
        until { rig.db.clips().byId(old) == null }
        assertThat(rig.db.clips().byId(young)).isNotNull()
        rig.pass(11_000)
        until { rig.db.clips().byId(young) == null }
    }
}
