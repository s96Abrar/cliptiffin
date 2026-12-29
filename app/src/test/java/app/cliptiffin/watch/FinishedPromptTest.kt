package app.cliptiffin.watch

import app.cliptiffin.core.WatchState
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.ready
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FinishedPromptTest {
    private val second = 1_000L
    private val day = 86_400_000L

    private suspend fun Rig.askedAfter(ms: Long, clipId: Long): Long? {
        finished.open(clipId)
        clock.advanceBy(ms)
        finished.appIsInFront()
        return finished.clipToAsk.first()
    }

    @Test
    fun `TC-WCH-2 asks between 20 seconds and 7 days`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        assertThat(rig.askedAfter(19 * second, id)).isNull()
        assertThat(rig.askedAfter(20 * second, id)).isEqualTo(id)
        assertThat(rig.askedAfter(7 * day, id)).isEqualTo(id)
        assertThat(rig.askedAfter(7 * day + second, id)).isNull()
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.WATCHING)
    }

    @Test
    fun `TC-WCH-2 a card never appears while the app is looked at`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        rig.finished.open(id)
        rig.clock.advanceBy(60 * second)
        assertThat(rig.finished.clipToAsk.first()).isNull()
        rig.finished.appIsInFront()
        assertThat(rig.finished.clipToAsk.first()).isEqualTo(id)
        assertThat(rig.library().ready { it.finishCard != null }.finishCard!!.title).isEqualTo("Clip 1")
    }

    @Test
    fun `TC-WCH-3 the app was stopped meanwhile`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        rig.finished.open(id)
        rig.clock.advanceBy(60 * second)
        val next = rig.prompt()
        next.appIsInFront()
        assertThat(next.clipToAsk.first()).isEqualTo(id)
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.WATCHING)
    }

    @Test
    fun `TC-WCH-5 the answers`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        val model = rig.library()
        rig.askedAfter(60 * second, id)
        model.answerFinished(id, watched = false)
        assertThat(rig.finished.clipToAsk.first { it == null }).isNull()
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.WATCHING)

        rig.askedAfter(60 * second, id)
        model.answerFinished(id, watched = true)
        rig.clips.clip(id).first { it!!.row.watchState == WatchState.WATCHED }
        rig.messages.tapped(rig.messages.current.first { it != null }!!)
        rig.clips.clip(id).first { it!!.row.watchState == WatchState.WATCHING }
        assertThat(rig.finished.clipToAsk.first()).isNull()
    }

    @Test
    fun `TC-WCH-5 the clip is deleted, or its status set by hand`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        val other = rig.clip(2)
        val model = rig.library()
        rig.askedAfter(60 * second, id)
        rig.finished.forget(listOf(other))
        assertThat(rig.finished.clipToAsk.first()).isEqualTo(id)
        model.delete(listOf(id))
        rig.finished.clipToAsk.first { it == null }

        rig.askedAfter(60 * second, other)
        rig.clipPage(other).setStatus(WatchState.NOT_WATCHED)
        rig.finished.clipToAsk.first { it == null }
    }

    @Test
    fun `nothing is written down when nothing opens`() = rigTest { rig ->
        val id = rig.clip(1)
        assertThat(rig.finished.open(id)).isNull()
        assertThat(rig.finished.open(99)).isNull()
        assertThat(rig.settings.settings.first().pendingFinish).isEqualTo(null as PendingFinish?)
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.NOT_WATCHED)
    }

    @Test
    fun `an app that does not start leaves everything as it was`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val earlier = rig.clip(1)
        val id = rig.clip(2)
        rig.finished.open(earlier)
        val question = rig.settings.settings.first().pendingFinish
        rig.finished.open(id)
        rig.finished.notOpened(id)
        assertThat(rig.clips.clip(id).first()!!.row.watchState).isEqualTo(WatchState.NOT_WATCHED)
        assertThat(rig.settings.settings.first().pendingFinish).isEqualTo(question)
        // Said twice, or about another clip, it changes nothing.
        rig.finished.notOpened(id)
        rig.finished.notOpened(earlier)
        assertThat(rig.clips.clip(earlier).first()!!.row.watchState).isEqualTo(WatchState.WATCHING)
    }

    @Test
    fun `a watched clip that is opened again takes the question about another one away`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val first = rig.clip(1)
        val watched = rig.clip(2, state = WatchState.WATCHED)
        rig.finished.open(first)
        rig.finished.open(watched)
        assertThat(rig.settings.settings.first().pendingFinish).isEqualTo(null as PendingFinish?)
    }
}
