package app.cliptiffin.ui.clip

import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClipViewModelTest {

    private suspend fun ClipViewModel.ready(until: (ClipUiState.Ready) -> Boolean = { true }) =
        state.first { it is ClipUiState.Ready && until(it) } as ClipUiState.Ready

    @Test
    fun `shows the clip, and Gone when it is deleted`() = rigTest { rig ->
        val id = rig.clip(1)
        val model = rig.clipPage(id)
        assertThat(model.ready().clip.row.title).isEqualTo("Clip 1")
        rig.network.state.value = NetworkState.OFFLINE
        assertThat(model.ready { it.offline }.askFinished).isFalse()
        rig.clips.delete(listOf(id))
        model.state.first { it == ClipUiState.Gone }
        assertThat(rig.clipPage(99).state.first { it != ClipUiState.Loading }).isEqualTo(ClipUiState.Gone)
    }

    @Test
    fun `TC-REN-2 the original name again`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.clips.rename(id, "Mine")
        assertThat(rig.db.clips().byId(id)!!.titleEdited).isTrue()
        rig.clips.rename(id, null)
        val clip = rig.db.clips().byId(id)!!
        assertThat(clip.title).isNull()
        assertThat(clip.metaState).isEqualTo(MetaState.PENDING)
        assertThat(rig.details.calls.get()).isEqualTo(1)
        rig.clips.applyBasic(id, BasicDetails("Clip 1", null, null))
        assertThat(rig.clipPage(id).ready { it.clip.row.title != null }.clip.row.title).isEqualTo("Clip 1")
    }

    @Test
    fun `status by hand has no Undo, the finished card has`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        val model = rig.clipPage(id)
        model.setStatus(WatchState.WATCHED)
        model.ready { it.clip.row.watchState == WatchState.WATCHED }
        assertThat(rig.messages.current.value).isNull()
        model.setStatus(WatchState.NOT_WATCHED)
        model.ready { it.clip.row.watchState == WatchState.NOT_WATCHED }

        assertThat(model.openOutside()).isNotNull()
        rig.clock.advanceBy(30_000)
        rig.finished.appIsInFront()
        model.ready { it.askFinished }
        model.answerFinished(true)
        assertThat(model.ready { !it.askFinished }.clip.row.id).isEqualTo(id)
        assertThat(rig.messages.current.first { it != null }!!.words).containsExactly(Words.text(R.string.snack_marked_watched))
    }

    @Test
    fun `check again asks for this clip, whatever went wrong`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.clips.applyDetailsError(id, ErrorCode.LOGIN_REQUIRED)
        val model = rig.clipPage(id)
        assertThat(model.ready().clip.metaError).isEqualTo(ErrorCode.LOGIN_REQUIRED)
        model.tryDetailsAgain()
        until { rig.db.clips().byId(id)!!.metaState != MetaState.FAILED }
        assertThat(rig.details.calls.get()).isEqualTo(1)
    }

    @Test
    fun `the page of a share link becomes the page of the older clip`() = rigTest { rig ->
        val old = rig.clip(1, Platform.FACEBOOK)
        val new = rig.clip(2, Platform.FACEBOOK)
        val model = rig.clipPage(new)
        model.ready()
        rig.moved.moved(new, old)
        assertThat(model.ready { it.clip.row.id == old }.clip.row.title).isEqualTo("Clip 1")
    }
}
