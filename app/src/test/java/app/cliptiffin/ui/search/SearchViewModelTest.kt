package app.cliptiffin.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.FoundIn
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.nav.Route
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchViewModelTest {
    private suspend fun SearchViewModel.found(words: String) = state.first { it.hitsFor == words && it.hits != null && !it.searching }.hits!!
    private suspend fun Rig.text(n: Int, vararg lines: String) = clip(n).also { id -> transcripts.replace(id, null, TranscriptSource.IMPORTED, lines.mapIndexed { i, text -> Segment(i * 1_000L, i * 1_000L + 900, text) }) }

    @Test
    fun `TC-SRCH-1 title, author and text, each opened where it was found`() = rigTest { rig ->
        val title = rig.clip(1, title = "Soak dal overnight")
        val text = rig.text(2, "Wash the rice", "then soak it", "and wait")
        val page = rig.searchPage()
        page.type("soak")
        val hits = page.found("soak")
        assertThat(hits.map { it.row.id to it.foundIn }).containsExactly(title to FoundIn.TITLE, text to FoundIn.TEXT).inOrder()
        assertThat(page.open(hits[0])).isEqualTo(Route.Clip(title))
        assertThat(page.open(hits[1])).isEqualTo(Route.Transcript(text, line = 1))
        assertThat(rig.reader(text, line = 1).state.first { it is app.cliptiffin.ui.transcript.TranscriptUiState.Ready }.let { (it as app.cliptiffin.ui.transcript.TranscriptUiState.Ready).startLine }).isEqualTo(1)
    }

    /** What the index finds must also be what the screen marks. */
    @Test
    fun `TC-SRCH-2 what is found is marked, in every script`() = rigTest { rig ->
        val cases = listOf("চা" to "আগে চাল ধুয়ে নিন", "কি" to "সে কি এলো", "সম\u09DF" to "এখন সম\u09AF\u09BC নেই", "كتاب" to "هذا كِتَابٌ جديد", "cafe" to "un café noir", "नमस्ते" to "वह नमस्ते बोला", "don't" to "I don't know")
        cases.forEachIndexed { index, (_, line) -> rig.text(index + 1, "x", line) }
        for ((typed, line) in cases) {
            val page = rig.searchPage()
            page.type(typed)
            val hit = page.found(typed).single()
            assertWithMessage(typed).that(hit.lines[1].text).isEqualTo(line)
            assertWithMessage(typed).that(Highlights.around(hit, typed).places).hasSize(1)
        }
        val none = rig.searchPage()
        none.type("কু")
        assertThat(none.found("কু")).isEmpty()
    }

    @Test
    fun `TC-SRCH-3 signs are text, and one letter is too few`() = rigTest { rig ->
        rig.text(1, "a \"quoted\" OR - word's")
        for (odd in listOf("\"\"", "**", "OR", "--", "''", "\"*", "NEAR/2", "a^b", ") (")) {
            val page = rig.searchPage()
            page.type(odd)
            page.found(odd.trim())
        }
        val page = rig.searchPage()
        page.type("a")
        assertThat(page.state.first { it.query == "a" }.hits).isNull()
    }

    @Test
    fun `old results stay while the owner types, and only the last words are searched`() = rigTest { rig ->
        rig.text(1, "soak the rice")
        var gate = CompletableDeferred(Unit)
        var searches = 0
        val page = rig.searchPage(pause = { gate.await(); searches++ })
        page.type("soak")
        page.found("soak")
        gate = CompletableDeferred()
        page.type("ri")
        page.type("ric")
        page.type("rice")
        val waiting = page.state.first { it.query == "rice" && it.searching }
        assertThat(waiting.hits).hasSize(1)
        assertThat(waiting.hitsFor).isEqualTo("soak")
        gate.complete(Unit)
        page.found("rice")
        assertThat(searches).isEqualTo(2)
        page.type("")
        assertThat(page.state.first { it.query.isEmpty() && !it.searching }.hits).isNull()
    }

    /** The words change at once, the results only when the search before has let go. Here that takes as long as the test likes. */
    @Test
    fun `an emptied box never stands beside the old results, not even for a moment`() = rigTest { rig ->
        rig.text(1, "soak the rice")
        var gate = CompletableDeferred(Unit)
        val page = rig.searchPage(pause = { withContext(NonCancellable) { gate.await() } })
        page.type("soak")
        page.found("soak")
        gate = CompletableDeferred()
        page.type("rice")
        page.state.first { it.query == "rice" && it.searching }
        page.type("")
        val emptied = page.state.first { it.query.isEmpty() }
        gate.complete(Unit)
        assertThat(emptied.hits).isNull()
        assertThat(emptied.searching).isFalse()
    }

    @Test
    fun `the last five searches that led somewhere`() = rigTest { rig ->
        rig.text(1, "one two three four five six seven")
        val page = rig.searchPage()
        for (word in listOf("one", "two", "three", "four", "five", "six", "TWO")) {
            page.type(word)
            page.open(page.found(word).single())
        }
        page.type("seven")
        page.found("seven")                                             // looked at, not opened
        assertThat(rig.settings.settings.first { it.recentSearches.firstOrNull() == "TWO" }.recentSearches).containsExactly("TWO", "six", "five", "four", "three").inOrder()
        page.clearRecent()
        assertThat(page.state.first { it.recent.isEmpty() }.recent).isEmpty()
    }

    @Test
    fun `coming back shows what has changed, and a restart keeps the words`() = rigTest { rig ->
        val clip = rig.text(1, "soak")
        val saved = SavedStateHandle()
        val page = rig.searchPage(saved)
        page.type("soak")
        page.found("soak")
        rig.transcripts.remove(clip)
        page.refresh()
        page.state.first { it.hits?.isEmpty() == true }
        // It searches at once. Wait for that: the database closes with the test.
        val again = rig.searchPage(saved)
        assertThat(again.state.value.query).isEqualTo("soak")
        assertThat(again.found("soak")).isEmpty()
    }
}
