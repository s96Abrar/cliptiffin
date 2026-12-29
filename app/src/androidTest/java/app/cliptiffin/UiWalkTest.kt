package app.cliptiffin

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.testing.CleanApp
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

            clean.fill()
            compose.wait(hasContentDescription("One-pot chicken", substring = true))
            savePhoneScreenshot("walk-04-library")
            tapIcon("Show and sort")
            compose.wait(hasContentDescription("Newest first"))
            savePhoneScreenshot("walk-05-show-and-sort")
            goBack()
            compose.waitGone(hasContentDescription("Newest first"))

            compose.onNode(hasContentDescription("One-pot chicken", substring = true) and hasClickAction()).performTouchInput { longClick(center) }
            compose.wait(hasText("1 selected"))
            savePhoneScreenshot("walk-06-selecting")
            goBack()
            compose.waitGone(hasText("1 selected"))

            // The middle of a row is its text, so the clip opens.
            compose.onNode(hasContentDescription("One-pot chicken", substring = true) and hasClickAction()).performClick()
            compose.wait(hasText("One-pot chicken biryani, no oven") and isHeading())
            savePhoneScreenshot("walk-07-clip")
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
            compose.wait(hasContentDescription("One-pot chicken", substring = true))

            tap("Downloads")
            compose.waitForIdle()
            savePhoneScreenshot("walk-10-downloads")
            tap("Settings")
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
