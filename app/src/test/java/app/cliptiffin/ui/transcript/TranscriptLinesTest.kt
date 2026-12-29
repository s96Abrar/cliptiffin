package app.cliptiffin.ui.transcript

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.cliptiffin.Look
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.TranscriptView
import app.cliptiffin.matchesLooks
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TranscriptLinesTest {
    @get:Rule val compose = createComposeRule()

    private fun ready(lines: List<Segment>, query: String = "", current: Int = 0, times: Boolean = true, opens: LineTarget = LineTarget.STORED_COPY, start: Int = 0): TranscriptUiState.Ready {
        val matches = lines.indices.filter { Highlights.ofPart(lines[it].text, query).isNotEmpty() }
        return TranscriptUiState.Ready(
            Samples.redis, TranscriptView("bn", TranscriptSource.CAPTIONS, lines), hasTimes = true, showTimes = times, query = query, matches = matches,
            currentMatch = if (matches.isEmpty()) -1 else current, linesOpen = opens, startLine = start,
        )
    }

    private val many = List(50_000) { Segment(it * 1_000L, it * 1_000L + 900, "line $it.") }

    @Test
    fun `TC-RDR-2 it opens at its line, and a tap says which one`() {
        val tapped = mutableListOf<Long>()
        compose.setContent { ClipTiffinTheme { TranscriptLines(ready(many, start = 40_000), { tapped += it.startMs }) { Text("header") } } }
        compose.onNodeWithText("line 40000.").assertIsDisplayed().performClick()
        assertThat(tapped).containsExactly(40_000_000L)
        // Only what can be seen exists.
        assertThat(compose.onAllNodes(hasText("line ", substring = true)).fetchSemanticsNodes().size).isLessThan(60)
        val action = compose.onNodeWithText("line 40000.").fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)!!
        assertThat(action.label).isEqualTo("Play from 11 hours 6 minutes")
    }

    @Test
    fun `TC-RDR-1 the next match comes into view, also from far away`() {
        val lines = many.take(5_000).mapIndexed { index, line -> if (index in setOf(10, 4_900)) line.copy(text = "needle $index") else line }
        var state by mutableStateOf(ready(lines))
        compose.setContent { ClipTiffinTheme { TranscriptLines(state, { }) { Text("header") } } }
        state = ready(lines, "needle")
        compose.onNodeWithText("needle 10").assertIsDisplayed()
        state = ready(lines, "needle", current = 1)
        compose.onNodeWithText("needle 4900").assertIsDisplayed()
        state = ready(lines, "needle", current = 0)
        compose.onNodeWithText("needle 10").assertIsDisplayed()
    }

    @Test
    fun `TC-RDR-2 a Facebook clip that isn't stored has lines that do nothing`() {
        var state by mutableStateOf(ready(many.take(3), opens = LineTarget.NOTHING))
        compose.setContent { ClipTiffinTheme { TranscriptLines(state, { error("tapped") }) { Text("header") } } }
        compose.onNodeWithText("line 0.").assertHasNoClickAction()
        state = ready(many.take(3), opens = LineTarget.YOUTUBE)
        compose.onNodeWithText("line 0.").assertHasClickAction()
    }

    private val mixed = listOf(
        Segment(0, 4_000, "Most teams add a cache and then spend a year fixing it."),
        Segment(4_000, 8_000, "আগে চাল ধুয়ে নিন, তারপর ক্ষীর বসান।"),
        Segment(8_000, 12_000, "هذا كِتَابٌ جديد عن cache في البيت"),
        Segment(-1, -1, "A line without a time, with সময় and كتاب in it."),
        Segment(3_605_000, 3_608_000, "Un café, s’il vous plaît."),
    )

    @Test
    fun `TC-UI-1 lines in every script`() = compose.matchesLooks("transcript-lines", Look.everywhere) {
        Box(Modifier.fillMaxSize()) { TranscriptLines(ready(mixed), { }) { Text("header", style = MaterialTheme.typography.titleLarge) } }
    }

    @Test
    fun `TC-UI-1 matches in every script`() = compose.matchesLooks("transcript-match", listOf(Look.LIGHT, Look.DARK, Look.LARGE_TEXT)) { MatchSamples() }
}
