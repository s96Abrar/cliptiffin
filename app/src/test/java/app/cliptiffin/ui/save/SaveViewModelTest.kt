package app.cliptiffin.ui.save

import androidx.lifecycle.SavedStateHandle
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.WatchState
import app.cliptiffin.watch.PendingFinish
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.testing.done
import app.cliptiffin.testing.jobTypes
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SaveViewModelTest {
    private val link = "https://youtu.be/dQw4w9WgXcQ?si=x"

    @Test
    fun `TC-SAVE-1 saves, says so and asks for details`() = rigTest { rig ->
        val model = rig.save()
        model.save("Look at this $link", "How to soak rice")
        val done = model.done()
        assertThat(done.alreadySaved).isFalse()
        assertThat(done.clip.watchState).isEqualTo(WatchState.NOT_WATCHED)
        assertThat(rig.details.calls.get()).isEqualTo(1)
        // TC-SAVE-8: a saved link downloads nothing
        assertThat(rig.jobTypes()).isEqualTo(emptyList<JobType>())
    }

    @Test
    fun `only the first save ever says where to find it`() = rigTest { rig ->
        val first = rig.save().apply { save(link) }.done()
        assertThat(first.firstEver).isTrue()
        rig.settings.settings.first { it.firstSaveDone }
        assertThat(rig.save().apply { save("https://youtu.be/AAAAAAAAAAA") }.done().firstEver).isFalse()
    }

    @Test
    fun `TC-SAVE-4 offline`() = rigTest { rig ->
        rig.network.state.value = NetworkState.OFFLINE
        val done = rig.save().apply { save(link) }.done()
        assertThat(done.offline).isTrue()
        assertThat(rig.db.clips().waitingForDetails()).hasSize(1)
    }

    @Test
    fun `TC-SAVE-5 texts without a link we can use`() = rigTest { rig ->
        listOf("" to ErrorCode.NO_LINK, "just words" to ErrorCode.NO_LINK, "https://vimeo.com/1" to ErrorCode.UNSUPPORTED_SITE).forEach { (text, code) ->
            val model = rig.save()
            model.save(text)
            assertThat(model.state.first { it is SaveUiState.Rejected }).isEqualTo(SaveUiState.Rejected(code))
        }
        assertThat(rig.db.clips().waitingForDetails()).isEmpty()
    }

    @Test
    fun `TC-SAVE-5 a link behind the limit is not looked for`() = rigTest { rig ->
        val model = rig.save()
        model.save("x".repeat(SaveViewModel.MOST_TEXT) + " " + link)
        assertThat(model.state.first { it is SaveUiState.Rejected }).isEqualTo(SaveUiState.Rejected(ErrorCode.NO_LINK))
    }

    @Test
    fun `TC-SAVE-7 after a refusal the owner can try again`() = rigTest { rig ->
        val model = rig.save()
        model.save("nothing")
        model.state.first { it is SaveUiState.Rejected }
        model.again()
        model.state.first { it == SaveUiState.Saving }
        model.save(link)
        model.done()
    }

    @Test
    fun `a sheet that Android brings back doesn't save again`() = rigTest { rig ->
        val kept = SavedStateHandle()
        val clip = rig.save(kept).apply { save(link) }.done().clip
        rig.clock.advanceBy(60_000)
        val back = rig.save(kept)
        back.save(link)
        val done = back.done()
        assertThat(done.clip.id).isEqualTo(clip.id)
        assertThat(done.alreadySaved).isFalse()
        assertThat(rig.db.clips().byId(clip.id)!!.savedAt).isEqualTo(clip.savedAt)
    }

    @Test
    fun `TC-REN-1 the name given on the sheet stays when details arrive`() = rigTest { rig ->
        val model = rig.save()
        model.save(link)
        val id = model.done().clip.id
        model.rename("  Rice  ")
        model.state.first { (it as SaveUiState.Done).clip.title == "Rice" }
        rig.clips.applyBasic(id, BasicDetails("How to soak rice", "Dev Notes", null))
        val shown = model.state.first { (it as SaveUiState.Done).clip.author == "Dev Notes" } as SaveUiState.Done
        assertThat(shown.clip.title).isEqualTo("Rice")
    }

    @Test
    fun `TC-WCH-4 a watched clip stays Watched and can be watched again`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1, state = WatchState.WATCHED)
        val model = rig.save()
        model.save("https://youtu.be/aaaaaaaaaa1")
        val done = model.done()
        assertThat(done.alreadySaved).isTrue()
        assertThat(done.clip.watchState).isEqualTo(WatchState.WATCHED)
        assertThat(model.watchAgain(id)!!.`package`).isEqualTo("com.google.android.youtube")
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.WATCHED)
        assertThat(rig.settings.settings.first().pendingFinish).isEqualTo(null as PendingFinish?)
    }

    @Test
    fun `the sheet follows a share link that turns out to be an older clip`() = rigTest { rig ->
        val old = rig.clip(1, app.cliptiffin.core.Platform.FACEBOOK)
        val model = rig.save()
        model.save("https://www.facebook.com/share/r/1AbCdEfGhI/")
        val new = model.done().clip.id
        val link = (app.cliptiffin.link.LinkParser.parse("https://www.facebook.com/reel/100001") as app.cliptiffin.core.Outcome.Ok).value
        val remaining = rig.clips.applyResolved(new, link)
        rig.moved.moved(new, remaining)
        assertThat(remaining).isEqualTo(old)
        model.state.first { (it as SaveUiState.Done).clip.id == old }
        model.rename("Lunch")
        assertThat(rig.clips.clip(old).first { it?.row?.title == "Lunch" }).isNotNull()
    }
}
