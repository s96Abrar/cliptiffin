package app.cliptiffin.ui.shareout

import android.content.Intent
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.share.LARGE_VIDEO_BYTES
import app.cliptiffin.share.ShareKind
import app.cliptiffin.share.ShareTarget
import app.cliptiffin.testing.jobTypes
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ShareViewModelTest {
    private suspend fun ShareViewModel.shows(what: (ShareUiState) -> Boolean) = state.first { it != null && what(it) }!!

    @Test
    fun `TC-SHR-4 the link first, sizes, and the hint from one byte over`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val id = rig.clip(1)
        rig.file(id, bytes = LARGE_VIDEO_BYTES)
        val page = rig.sharePage(id)
        val first = page.shows { true }
        assertThat(first.kind).isEqualTo(ShareKind.LINK)
        assertThat(first.missing).isFalse()
        assertThat(first.bytes).isNull()
        assertThat(first.targets).containsExactly(ShareTarget("com.whatsapp", "WhatsApp"))

        page.choose(ShareKind.VIDEO)
        val video = page.shows { it.kind == ShareKind.VIDEO }
        assertThat(video.bytes).isEqualTo(LARGE_VIDEO_BYTES)
        assertThat(video.large).isFalse()
        val other = rig.clip(2)
        rig.file(other, bytes = LARGE_VIDEO_BYTES + 1)
        rig.file(other, MediaKind.AUDIO, bytes = LARGE_VIDEO_BYTES + 1)
        assertThat(rig.sharePage(other, ShareKind.VIDEO).shows { true }.large).isTrue()
        assertThat(rig.sharePage(other, ShareKind.AUDIO).shows { true }.large).isFalse()
    }

    @Test
    fun `TC-SHR-5 not on the phone - get it, then share`() = rigTest { rig ->
        val id = rig.clip(1)
        val page = rig.sharePage(id, ShareKind.AUDIO)
        assertThat(page.shows { true }.missing).isTrue()
        page.getThenShare()
        until { rig.jobTypes() == listOf(JobType.AUDIO) }
        assertThat(rig.db.jobs().observe().first().single().job.thenShare).isTrue()
    }

    @Test
    fun `a file that was deleted in the gallery isn't offered`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        rig.gallery.files.clear()
        assertThat(rig.sharePage(id, ShareKind.VIDEO).shows { it.missing }.bytes).isNull()
        assertThat(rig.db.media().allOfClip(id)).isEmpty()
    }

    @Test
    fun `deleted while the sheet is open - says so, starts nothing, offers to get it again`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        val page = rig.sharePage(id, ShareKind.VIDEO)
        page.shows { !it.missing }
        rig.gallery.files.clear()
        page.send(null, { error("nothing may start") }, { error("nothing was sent") })
        assertThat(rig.messages.current.first { it != null }!!.words).containsExactly(Words.text(R.string.player_gone))
        page.shows { it.missing }
    }

    @Test
    fun `TC-SHR-2 an app that doesn't start - the phone's menu instead`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val id = rig.clip(1)
        val started = mutableListOf<Intent>()
        var sent = 0
        val page = rig.sharePage(id)
        page.send(ShareTarget("com.whatsapp", "WhatsApp"), { started += it; it.action == Intent.ACTION_CHOOSER }, { sent++ })
        until { sent == 1 }
        assertThat(started.map { it.action }).containsExactly(Intent.ACTION_SEND, Intent.ACTION_CHOOSER).inOrder()
    }
}
