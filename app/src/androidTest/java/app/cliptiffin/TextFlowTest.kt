package app.cliptiffin

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.assertBelowClock
import app.cliptiffin.testing.goBack
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.wait
import app.cliptiffin.testing.waitGone
import app.cliptiffin.transcript.Segment
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Phase 8 on a phone. Nobody pastes a code here, so nothing can reach the service. */
@RunWith(AndroidJUnit4::class)
class TextFlowTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private fun text(id: Int, vararg values: Any) = clean.app.getString(id, *values)
    private fun tap(what: SemanticsMatcher) = compose.onNode(what and hasClickAction()).performClick()

    @Test
    fun TC_SRCH_1_from_a_spoken_word_to_its_line_and_back() = runTest(timeout = 3.minutes) {
        clean.firstRun(done = true)
        val clip = clean.fill()[1]
        val lines = List(400) { Segment(it * 50L, it * 50L + 40, if (it == 300) "তারপর চাল ভিজিয়ে রাখুন" else "Line $it of the text") }
        clean.app.container.transcriptRepository.replace(clip, "bn", TranscriptSource.CAPTIONS, lines)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.wait(hasText(text(R.string.lib_search_hint)))
            tap(hasText(text(R.string.lib_search_hint)))
            compose.wait(hasSetTextAction())
            compose.onNode(hasSetTextAction()).performTextInput("চাল")
            compose.wait(hasText("চাল ভিজিয়ে", substring = true) and hasClickAction())
            savePhoneScreenshot("text-1-search")
            tap(hasText("চাল ভিজিয়ে", substring = true))

            // The 301st line can be seen without scrolling, on the page and not in the list of results.
            compose.wait(hasText("Line 301 of the text"))
            // Tapping the line would open YouTube, so nobody does that here. TranscriptViewModelTest shows the address.
            compose.onNode(hasText("তারপর চাল ভিজিয়ে রাখুন")).assertIsDisplayed()
            compose.assertBelowClock(hasContentDescription(text(R.string.a11y_back)))
            savePhoneScreenshot("text-2-reader")
            goBack()
            compose.wait(hasSetTextAction() and hasText("চাল"))
        }
    }

    @Test
    fun TC_TRN_8_step_B_is_there_again_after_a_restart() = runTest(timeout = 3.minutes) {
        clean.firstRun(done = true)
        val clip = clean.fill().first()
        val now = clean.app.container.clock.now()
        clean.app.container.database.jobs().insert(
            JobEntity(clipId = clip, type = JobType.TRANSCRIPT, state = JobState.FAILED, errorCode = ErrorCode.SERVICE_KEY_NEEDED, needsMedia = false, createdAt = now, updatedAt = now),
        )
        val kind = text(R.string.kind_text)
        val failed = hasContentDescription(text(R.string.a11y_failed, kind, text(R.string.err_service_key_needed_short))) and hasClickAction()
        val unfinished = hasContentDescription(text(R.string.a11y_slot_empty, kind)) and hasClickAction()
        val stepB = hasText(text(R.string.help_b_title))
        ActivityScenario.launch<MainActivity>(MainActivity.openingClip(clean.app, clip)).use { phone ->
            compose.wait(failed)
            compose.onNode(failed).performScrollTo().performClick()
            compose.wait(hasText(text(R.string.help_a_setup)))
            savePhoneScreenshot("text-3-help-a")
            tap(hasText(text(R.string.help_a_setup)))
            compose.wait(stepB)
            savePhoneScreenshot("text-4-help-b")
            goBack()
            compose.waitGone(stepB)
            compose.wait(unfinished)

            phone.recreate()
            compose.wait(unfinished)
            compose.onNode(unfinished).performScrollTo().performClick()
            compose.wait(stepB)
            goBack()
            compose.waitGone(stepB)
        }
    }
}
