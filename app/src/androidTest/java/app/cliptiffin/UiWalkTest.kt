package app.cliptiffin

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.db.JobEntity
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.assertBelowClock
import app.cliptiffin.testing.goBack
import app.cliptiffin.testing.goBackPastKeyboard
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.tapInOtherApp
import app.cliptiffin.testing.wait
import app.cliptiffin.testing.waitGone
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** TC-UI-2: opens every screen built so far. Later phases add theirs. */
@RunWith(AndroidJUnit4::class)
class UiWalkTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private fun tap(text: String) = compose.onNode(hasText(text) and hasClickAction()).performClick()
    private fun tapIcon(name: String) = compose.onNode(hasContentDescription(name) and hasClickAction()).performClick()

    @Test
    fun TC_UI_2_walk_through_every_screen() = runTest {
        compose.enableAccessibilityChecks()
        clean.firstRun(done = false)
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.wait(hasText("Pack it now", substring = true))
            savePhoneScreenshot("walk-01-first-run")
            tap("Paste a link instead")
            compose.wait(hasText("Add a link"))
            savePhoneScreenshot("walk-02-add-link")
            goBack()
            compose.waitGone(hasText("Add a link"))
            compose.wait(hasText("Nothing saved yet"))
            savePhoneScreenshot("walk-03-empty-library")

            val ids = clean.fill()
            compose.wait(hasContentDescription("Night train", substring = true))
            savePhoneScreenshot("walk-04-library")
            tapIcon("Show and sort")
            compose.wait(hasContentDescription("Newest first"))
            savePhoneScreenshot("walk-05-show-and-sort")
            goBack()
            compose.waitGone(hasContentDescription("Newest first"))
            // The search field opens the search screen, which asks for words first.
            tap(clean.app.getString(R.string.lib_search_hint))
            compose.wait(hasText(clean.app.getString(R.string.search_prompt)))
            compose.assertBelowClock(hasContentDescription(clean.app.getString(R.string.a11y_back)))
            savePhoneScreenshot("walk-05b-search")
            compose.goBackPastKeyboard(hasText(clean.app.getString(R.string.search_prompt)))

            // The first clip: one further down can stand behind the bar.
            compose.onNode(hasContentDescription("Night train", substring = true) and hasClickAction()).performTouchInput { longClick(center) }
            compose.wait(hasText("1 selected"))
            savePhoneScreenshot("walk-06-selecting")
            goBack()
            compose.waitGone(hasText("1 selected"))

            // The middle of a row is its text, so the clip opens.
            compose.onNode(hasContentDescription("Night train", substring = true) and hasClickAction()).performClick()
            compose.wait(hasText("Night train through the hills") and isHeading())
            compose.assertBelowClock(hasContentDescription(clean.app.getString(R.string.a11y_back)))
            savePhoneScreenshot("walk-07-clip")
            // An empty video box asks for a quality first. Only the sheet is opened: nothing is tapped to get the video.
            val videoEmpty = clean.app.getString(R.string.a11y_slot_empty, clean.app.getString(R.string.kind_video))
            // The box is below the fold on a small phone.
            compose.onNode(hasContentDescription(videoEmpty) and hasClickAction()).performScrollTo().performClick()
            compose.wait(hasText(clean.app.getString(R.string.quality_title)))
            savePhoneScreenshot("walk-07b-quality")
            goBack()
            compose.waitGone(hasText(clean.app.getString(R.string.quality_title)))
            compose.onNode(hasContentDescription("Share") and hasClickAction()).performClick()
            compose.wait(hasText("Works everywhere"))
            savePhoneScreenshot("walk-07c-share")
            goBack()
            compose.waitGone(hasText("Works everywhere"))
            tapIcon("More options")
            tap(clean.app.getString(R.string.clip_add_text))
            // The sheet's own words: its title is also what the menu entry says.
            compose.wait(hasText(clean.app.getString(R.string.addtext_body)))
            savePhoneScreenshot("walk-07d-add-text")
            compose.goBackPastKeyboard(hasText(clean.app.getString(R.string.addtext_body)))
            tapIcon("More options")
            tap("Rename")
            compose.wait(hasText("Use the original name"))
            savePhoneScreenshot("walk-08-rename")
            compose.goBackPastKeyboard(hasText("Use the original name"))
            tapIcon("More options")
            tap("Delete clip")
            compose.wait(hasText("Undo"))
            savePhoneScreenshot("walk-09-undo")
            tap("Undo")
            compose.wait(hasContentDescription("Night train", substring = true))

            // Jobs that never start by themselves: an outdated engine, a rate limit and a finished video.
            val now = clean.app.container.clock.now()
            val jobs = clean.app.container.database.jobs()
            jobs.insert(JobEntity(clipId = ids[1], type = JobType.VIDEO, state = JobState.FAILED, quality = VideoQuality.P720, errorCode = ErrorCode.EXTRACTOR_OUTDATED, createdAt = now, updatedAt = now))
            jobs.insert(JobEntity(clipId = ids[2], type = JobType.VIDEO, state = JobState.FAILED, quality = VideoQuality.P720, errorCode = ErrorCode.RATE_LIMITED, retryAt = now + 3_600_000, createdAt = now, updatedAt = now))
            jobs.insert(JobEntity(clipId = ids[3], type = JobType.VIDEO, state = JobState.DONE, quality = VideoQuality.P720, createdAt = now, updatedAt = now))
            tap("Downloads")
            compose.wait(hasText(clean.app.getString(R.string.dl_needs_you)))
            savePhoneScreenshot("walk-10-downloads")
            // Without the notification permission the page has a "Settings" button of its own: take the one in the bar.
            compose.onNode(hasText("Settings") and isSelectable()).performClick()
            compose.wait(hasText("Export library"))
            savePhoneScreenshot("walk-11-settings")
            tap("How to save a clip")
            compose.wait(hasText("Pack it now", substring = true))
        }
    }

    @Test
    fun TC_LEX_4_through_the_real_file_picker() = runTest {
        clean.firstRun(done = true)
        clean.fill()
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.wait(hasText("Settings"))
            tap("Settings")
            compose.wait(hasText("Export library"))
            tap("Export library")
            compose.wait(hasText(clean.app.getString(R.string.dlg_export_button)) and hasClickAction())
            tap(clean.app.getString(R.string.dlg_export_button))
            tapInOtherApp("Save") { it.isEnabled && it.text?.toString().equals("Save", ignoreCase = true) }
            compose.wait(hasText(clean.app.resources.getQuantityString(R.plurals.snack_exported, 6, 6)))

            clean.app.container.database.openHelper.writableDatabase.execSQL("DELETE FROM clip")
            tap("Import library")
            compose.wait(hasText(clean.app.getString(R.string.dlg_import_button)) and hasClickAction())
            tap(clean.app.getString(R.string.dlg_import_button))
            tapInOtherApp("the exported file") { it.text?.startsWith("cliptiffin-library-") == true }
            compose.wait(hasText(clean.app.resources.getQuantityString(R.plurals.snack_imported, 6, 6)))
        }
    }
}
