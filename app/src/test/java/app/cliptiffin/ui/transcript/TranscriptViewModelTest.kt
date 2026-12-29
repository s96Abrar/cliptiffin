package app.cliptiffin.ui.transcript

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.jobTypes
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.transcript.Segment
import com.google.common.truth.Truth.assertThat
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

@RunWith(AndroidJUnit4::class)
class TranscriptViewModelTest {
    private val lines = listOf(Segment(0, 5_000, "Wash the rice"), Segment(5_000, 9_000, "Soak it"), Segment(9_000, 12_000, "Then more RICE"), Segment(3_600_000, 3_601_000, "চাল ধুয়ে নিন"))

    private suspend fun Rig.withText(n: Int, platform: Platform = Platform.YOUTUBE, segments: List<Segment> = lines) =
        clip(n, platform).also { transcripts.replace(it, "en", TranscriptSource.CAPTIONS, segments) }
    private suspend fun TranscriptViewModel.ready(until: (TranscriptUiState.Ready) -> Boolean = { true }) =
        state.first { it is TranscriptUiState.Ready && until(it) } as TranscriptUiState.Ready

    @Test
    fun `TC-RDR-1 hide times, copy with what is shown`() = rigTest { rig ->
        val saved = SavedStateHandle()
        val page = rig.reader(rig.withText(1), saved = saved)
        assertThat(page.ready().showTimes).isTrue()
        assertThat(page.copyAll()!!.lines().last()).isEqualTo("[1:00:00] চাল ধুয়ে নিন")
        page.toggleTimes()
        page.ready { !it.showTimes }
        assertThat(page.copyAll()!!.lines().first()).isEqualTo("Wash the rice")
        assertThat(rig.reader(1, saved = saved).ready().showTimes).isFalse()

        val plain = rig.reader(rig.withText(2, segments = listOf(Segment(-1, -1, "no time")))).ready()
        assertThat(Triple(plain.hasTimes, plain.showTimes, plain.linesOpen)).isEqualTo(Triple(false, false, LineTarget.NOTHING))
    }

    @Test
    fun `TC-RDR-1 a text too long for the clipboard isn't copied`() = rigTest { rig ->
        val page = rig.reader(rig.withText(1, segments = List(200) { Segment(-1, -1, "x".repeat(600)) }))
        page.ready()
        assertThat(page.copyAll()).isNull()
        assertThat(rig.messages.current.value).isNotNull()
    }

    @Test
    fun `TC-RDR-1 find goes round, and from capital to small letters`() = rigTest { rig ->
        val page = rig.reader(rig.withText(1))
        page.ready()
        page.find("rice")
        assertThat(page.ready { it.matches.size == 2 }.let { it.matches to it.currentMatch }).isEqualTo(listOf(0, 2) to 0)
        page.move(1)
        assertThat(page.ready { it.currentMatch == 1 }.matches).hasSize(2)
        page.move(1)
        page.ready { it.currentMatch == 0 }
        page.move(-1)
        page.ready { it.currentMatch == 1 }
        page.find("চাল")
        assertThat(page.ready { it.query == "চাল" && it.matches == listOf(3) }.currentMatch).isEqualTo(0)
        page.find("nowhere")
        assertThat(page.ready { it.query == "nowhere" && it.matches.isEmpty() }.currentMatch).isEqualTo(-1)
        page.move(1)
    }

    @Test
    fun `TC-RDR-2 where a tapped line leads`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val youTube = rig.withText(1)
        assertThat(rig.reader(youTube).ready().linesOpen).isEqualTo(LineTarget.YOUTUBE)
        assertThat(rig.reader(youTube).openOutside(9_999)!!.dataString).isEqualTo("https://www.youtube.com/watch?v=aaaaaaaaaa1&t=9s")
        assertThat(rig.reader(rig.withText(2, Platform.FACEBOOK)).ready().linesOpen).isEqualTo(LineTarget.NOTHING)
        for ((n, platform) in listOf(3 to Platform.YOUTUBE, 4 to Platform.FACEBOOK)) {
            val clip = rig.withText(n, platform)
            rig.file(clip)
            assertThat(rig.reader(clip).ready { it.linesOpen == LineTarget.STORED_COPY }).isNotNull()
        }
    }

    @Test
    fun `it begins at the line of a search result, or at what the player says`() = rigTest { rig ->
        val clip = rig.withText(1)
        suspend fun start(atMs: Long? = null, line: Int? = null) = rig.reader(clip, atMs, line).ready().startLine
        assertThat(start()).isEqualTo(0)
        assertThat(listOf(start(atMs = 0), start(atMs = 8_999), start(atMs = 9_000), start(atMs = 3_000_000), start(atMs = Long.MAX_VALUE))).containsExactly(0, 1, 2, 2, 3).inOrder()
        assertThat(listOf(start(line = 2), start(line = 99), start(line = -1), start(atMs = 0, line = 3))).containsExactly(2, 3, 0, 3).inOrder()
    }

    @Test
    fun `removed, asked for again, and the clip deleted`() = rigTest { rig ->
        val clip = rig.withText(1)
        val page = rig.reader(clip)
        page.ready()
        page.remove()
        page.state.first { it == TranscriptUiState.Missing }
        page.getAgain()
        until { rig.jobTypes() == listOf(JobType.TRANSCRIPT) }
        rig.clips.delete(listOf(clip))
        page.state.first { it == TranscriptUiState.Gone }
    }

    @Test
    fun `saved as a file, exactly as exported`() = rigTest { rig ->
        val page = rig.reader(rig.withText(1))
        page.ready()
        assertThat(page.suggestedName(srt = true)).isEqualTo("Clip 1.srt")
        val out = ByteArrayOutputStream()
        val to = Uri.parse("content://files/9")
        shadowOf(rig.context.contentResolver).registerOutputStream(to, out)
        page.saveAs(to, srt = true)
        assertThat(out.toString("UTF-8")).startsWith("1\n00:00:00,000 --> 00:00:05,000\nWash the rice\n")
        assertThat(rig.messages.current.value).isNotNull()
    }

    @Test
    fun `50,000 lines are there, and searched, without waiting`() = rigTest { rig ->
        val page = rig.reader(rig.withText(1, segments = List(50_000) { Segment(it * 1_000L, it * 1_000L + 900, "line number $it of many") }), line = 40_000)
        assertThat(page.ready().startLine).isEqualTo(40_000)
        page.find("49999")
        assertThat(page.ready { it.matches.isNotEmpty() }.matches).containsExactly(49_999)
    }
}
