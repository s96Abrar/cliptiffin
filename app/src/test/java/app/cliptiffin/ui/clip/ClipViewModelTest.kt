package app.cliptiffin.ui.clip

import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.link.BasicDetails
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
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
        // The row changes first, then the scheduler is asked: wait for the second.
        until { rig.details.calls.get() == 1 }
        assertThat(rig.db.clips().byId(id)!!.metaState).isNotEqualTo(MetaState.FAILED)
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

    @Test
    fun `TC-JOB-12 five quick taps make one job`() = rigTest { rig ->
        val id = rig.clip(1)
        val model = rig.clipPage(id)
        model.ready()
        repeat(5) { model.get(JobType.AUDIO) { error("audio never asks for a quality") } }
        until { rig.db.jobs().allOfClip(id).isNotEmpty() }
        assertThat(rig.db.jobs().allOfClip(id).map { it.type }).containsExactly(JobType.AUDIO)
    }

    @Test
    fun `a video without a saved quality asks first, and nothing starts`() = rigTest { rig ->
        val id = rig.clip(1)
        val model = rig.clipPage(id)
        model.ready()
        var asked = 0
        model.get(JobType.VIDEO) { asked++ }
        assertThat(asked).isEqualTo(1)
        assertThat(rig.db.jobs().allOfClip(id)).isEmpty()
        assertThat(model.ready { it.showSlotHint.not() }.showSlotHint).isFalse()
    }

    @Test
    fun `a video with a remembered quality starts at once`() = rigTest { rig ->
        rig.settings.update { it.copy(qualityYouTube = VideoQuality.P720) }
        val id = rig.clip(1)
        val model = rig.clipPage(id)
        assertThat(model.ready { it.quality == VideoQuality.P720 }.quality).isEqualTo(VideoQuality.P720)
        model.get(JobType.VIDEO) { error("the quality is known") }
        until { rig.db.jobs().allOfClip(id).isNotEmpty() }
        assertThat(rig.db.jobs().allOfClip(id).single().quality).isEqualTo(VideoQuality.P720)
    }

    @Test
    fun `getVideo with another quality replaces the waiting job, and remembers it`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.jobs.enqueue(id, JobType.VIDEO, VideoQuality.P720)
        val model = rig.clipPage(id)
        model.ready { it.jobs[JobType.VIDEO]?.state == JobState.QUEUED }
        model.getVideo(VideoQuality.P480, remember = true)
        until { rig.db.jobs().allOfClip(id).single().quality == VideoQuality.P480 }
        assertThat(rig.db.jobs().allOfClip(id)).hasSize(1)
        assertThat(rig.db.jobs().allOfClip(id).single().state).isEqualTo(JobState.QUEUED)
        assertThat(rig.settings.settings.first().qualityYouTube).isEqualTo(VideoQuality.P480)
    }

    @Test
    fun `removeFile, then Undo brings the row back and the file stays`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.VIDEO, bytes = 1_000)
        val uri = "content://fake/$id-VIDEO"
        val model = rig.clipPage(id)
        model.ready { it.clip.video != null }
        model.removeFile(MediaKind.VIDEO) { "$it bytes" }
        model.ready { it.clip.video == null }
        val message = rig.messages.current.first { it != null }!!
        assertThat(message.words.single().id).isEqualTo(R.string.snack_removed)
        rig.messages.tapped(message)
        model.ready { it.clip.video != null }
        assertThat(rig.gallery.files).containsKey(uri)
    }

    @Test
    fun `protect covers every stored file of the clip`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.VIDEO)
        rig.file(id, MediaKind.AUDIO)
        val model = rig.clipPage(id)
        model.ready { it.clip.video != null && it.clip.audio != null && !it.clip.video.isProtected }
        model.protect(true)
        until { rig.db.media().allOfClip(id).all { it.isProtected } }
        model.ready { it.clip.video!!.isProtected && it.clip.audio!!.isProtected }
    }

    @Test
    fun `a failed rate limit keeps its time for Try again`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.jobs.enqueue(id, JobType.VIDEO, VideoQuality.P720)
        val job = rig.db.jobs().ofType(id, JobType.VIDEO)!!.id
        rig.db.jobs().start(job, rig.clock.now())
        rig.db.jobs().fail(job, ErrorCode.RATE_LIMITED, retryAt = 9_000_000L, bytesNeeded = null, now = rig.clock.now())
        val model = rig.clipPage(id)
        val ready = model.ready { it.jobs[JobType.VIDEO]?.state == JobState.FAILED }
        assertThat(ready.jobs[JobType.VIDEO]!!.error!!.retryAtMs).isEqualTo(9_000_000L)
    }

    @Test
    fun `getVideo with the same quality leaves the job and its mobile data alone`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.jobs.enqueue(id, JobType.VIDEO, VideoQuality.P720)
        val job = rig.db.jobs().ofType(id, JobType.VIDEO)!!.id
        rig.jobs.useMobileData(job)
        val model = rig.clipPage(id)
        model.ready { it.jobs[JobType.VIDEO]?.state == JobState.QUEUED }
        val before = rig.appScope.coroutineContext.job.children.toSet()
        model.getVideo(VideoQuality.P720, remember = true)
        rig.appScope.coroutineContext.job.children.filter { it !in before }.toList().joinAll()
        assertThat(rig.settings.settings.first().qualityYouTube).isEqualTo(VideoQuality.P720)
        assertThat(rig.db.jobs().byId(job)!!.allowMetered).isTrue()
    }

    @Test
    fun `Cancel on the clip offers Undo, which queues it again`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.jobs.enqueue(id, JobType.VIDEO, VideoQuality.P720)
        val job = rig.db.jobs().ofType(id, JobType.VIDEO)!!.id
        rig.clipPage(id).cancel(job)
        until { rig.db.jobs().byId(job)!!.state == JobState.CANCELLED }
        val message = rig.messages.current.first { it != null }!!
        assertThat(message.words.single().id).isEqualTo(R.string.snack_cancelled)
        rig.messages.tapped(message)
        until { rig.db.jobs().byId(job)!!.state == JobState.QUEUED }
    }

    @Test
    fun `Use mobile data from the box lets that job go`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.jobs.enqueue(id, JobType.VIDEO, VideoQuality.P720)
        val job = rig.db.jobs().ofType(id, JobType.VIDEO)!!.id
        rig.clipPage(id).useMobileData(job)
        until { rig.db.jobs().byId(job)!!.allowMetered }
    }

    @Test
    fun `getVideo without remembering leaves the setting alone`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.clipPage(id).getVideo(VideoQuality.P480, remember = false)
        until { rig.db.jobs().allOfClip(id).isNotEmpty() }
        assertThat(rig.settings.settings.first().qualityYouTube).isNull()
    }

    @Test
    fun `a removed file is deleted once Undo has passed`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, MediaKind.VIDEO)
        val uri = "content://fake/$id-VIDEO"
        val model = rig.clipPage(id)
        model.ready { it.clip.video != null }
        model.removeFile(MediaKind.VIDEO) { "$it" }
        model.ready { it.clip.video == null }
        rig.clock.time += 60_000
        rig.later.advanceTimeBy(60_000)
        until { uri !in rig.gallery.files }
    }
}
