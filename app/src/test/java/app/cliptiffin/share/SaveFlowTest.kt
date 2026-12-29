package app.cliptiffin.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.MainActivity
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.data.SaveResult
import app.cliptiffin.jobs.WorkDetailsScheduler
import app.cliptiffin.testing.NoRealWork
import app.cliptiffin.testing.until
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** From another app's share menu to the clip's own page, with the real activities and the real container. */
@RunWith(RobolectricTestRunner::class)
class SaveFlowTest {

    @get:Rule(order = 0)
    val work = NoRealWork()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val app = ApplicationProvider.getApplicationContext<ClipTiffinApp>()
    private val link = "https://youtu.be/dQw4w9WgXcQ?si=abc"

    private fun share(change: Intent.() -> Unit = { putExtra(Intent.EXTRA_TEXT, link) }): Intent =
        Intent(app, ShareReceiverActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").apply(change)

    private fun wait(what: SemanticsMatcher) =
        compose.waitUntil(10_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

    private suspend fun library() = app.container.clipRepository.library(LibraryFilter(LibraryTab.ALL)).first()

    // The extras of an intent become a ViewModel's saved state unless the activity says otherwise.
    @Test
    fun `TC-SEC-3 extras named like the sheet's own state are ignored`() = runTest {
        val older = (app.container.clipRepository.save("https://youtu.be/aaaaaaaaaaa") as SaveResult.Saved).clipId
        val hostile = share {
            putExtra(Intent.EXTRA_TEXT, link)
            putExtra("savedClip", older)
            putExtra("alreadySaved", true)
        }
        ActivityScenario.launch<ShareReceiverActivity>(hostile).use {
            wait(hasContentDescription("Saved. YouTube video"))
            assertThat(library()).hasSize(2)
        }
    }

    @Test
    fun `TC-SEC-3 extras of the wrong kind can't crash a screen`() = runTest {
        ActivityScenario.launch<ShareReceiverActivity>(share { putExtra(Intent.EXTRA_TEXT, link); putExtra("savedClip", "x") }).use {
            wait(hasContentDescription("Saved. YouTube video"))
        }
        app.container.settingsRepository.update { it.copy(firstRunDone = true) }
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("filter", 1).putExtra("selected", "x")).use {
            wait(hasContentDescription("Add a link"))
        }
    }

    @Test
    fun `TC-SAVE-1 share, Saved, Open`() = runTest {
        ActivityScenario.launch<ShareReceiverActivity>(share()).use { scenario ->
            wait(hasContentDescription("Saved. YouTube video"))
            compose.onNode(hasText("Find it any time in ClipTiffin")).assertExists()
            val id = library().single().id
            until { WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(WorkDetailsScheduler.NOW).first().isNotEmpty() }

            compose.onNode(hasText("Open") and hasClickAction()).performClick()
            compose.waitForIdle()
            scenario.onActivity { assertThat(it.isFinishing).isTrue() }
            val next = shadowOf(app).nextStartedActivity
            assertThat(next.component!!.className).isEqualTo(MainActivity::class.java.name)
            assertThat(next.extras!!.keySet()).hasSize(1)
            assertThat(next.getLongExtra(next.extras!!.keySet().single(), 0)).isEqualTo(id)
        }
    }

    @Test
    fun `a turned phone doesn't save twice, and naming goes on`() = runTest {
        ActivityScenario.launch<ShareReceiverActivity>(share()).use { scenario ->
            wait(hasContentDescription("Saved. YouTube video"))
            compose.onNode(hasText("Add a name") and hasClickAction()).performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("Rice")
            scenario.recreate()
            wait(hasText("Rice"))
            compose.onNode(hasText("Save name") and hasClickAction()).performClick()
            wait(hasContentDescription("Saved. Rice"))
            assertThat(library().single().title).isEqualTo("Rice")
        }
    }

    @Test
    fun `TC-SEC-3 only the two texts of a share are looked at`() = runTest {
        val hostile = listOf(
            share { putExtra(Intent.EXTRA_TEXT, 5) },
            share { putExtra(Intent.EXTRA_STREAM, Uri.parse("file:///data/data/app.cliptiffin/databases/clips.db")) },
            share { data = Uri.parse(link) },
            share { action = Intent.ACTION_VIEW; data = Uri.parse(link); putExtra(Intent.EXTRA_TEXT, link) },
            share { clipData = ClipData.newPlainText("", link) },
        )
        hostile.forEach { intent ->
            ActivityScenario.launch<ShareReceiverActivity>(intent).use {
                wait(hasText("No link in that share"))
            }
        }
        assertThat(library()).isEmpty()
        assertThat(WorkManager.getInstance(app).getWorkInfosForUniqueWorkFlow(WorkDetailsScheduler.NOW).first()).isEmpty()
    }

    @Test
    fun `TC-SAVE-11 the shortcut saves the copied link`() = runTest {
        val clipboard = app.getSystemService(ClipboardManager::class.java)
        val shortcut = Intent(app, SaveCopiedActivity::class.java).setAction("app.cliptiffin.SAVE_COPIED")
        fun open(expected: SemanticsMatcher) = ActivityScenario.launch<SaveCopiedActivity>(shortcut).use { scenario ->
            // Robolectric gives no window the focus, a phone does.
            scenario.onActivity { it.onWindowFocusChanged(true) }
            wait(expected)
        }
        open(hasText("No link copied. Copy one, then try again."))
        clipboard.setPrimaryClip(ClipData.newPlainText("", link))
        open(hasContentDescription("Saved. YouTube video"))
        assertThat(library()).hasSize(1)
    }

    @Test
    fun `TC-FST-1 sharing works before the first run, which is then shown once`() = runTest {
        ActivityScenario.launch<ShareReceiverActivity>(share()).use { wait(hasContentDescription("Saved. YouTube video")) }
        val id = library().single().id
        // "Open" shows the clip, not the three steps
        ActivityScenario.launch<MainActivity>(MainActivity.openingClip(app, id)).use {
            wait(hasContentDescription("Watch in YouTube"))
            compose.onNode(hasText("Pack it now", substring = true)).assertDoesNotExist()
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            wait(hasText("Pack it now", substring = true))
            compose.onNode(hasText("Start") and hasClickAction()).performClick()
            wait(hasText("Library") and isHeading())
            it.recreate()
            wait(hasText("Library") and isHeading())
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            wait(hasText("Library") and isHeading())
            compose.onNode(hasText("Pack it now", substring = true)).assertDoesNotExist()
        }
    }

    @Test
    fun `TC-DEL-1 deleting on the clip's page shows Undo in the library`() = runTest {
        app.container.settingsRepository.update { it.copy(firstRunDone = true) }
        val id = (app.container.clipRepository.save(link) as SaveResult.Saved).clipId
        app.container.clipRepository.rename(id, "Rice")
        ActivityScenario.launch<MainActivity>(MainActivity.openingClip(app, id)).use {
            wait(hasText("Rice") and isHeading())
            // TC-REN-1 on S-03
            compose.onNode(hasContentDescription("More options")).performClick()
            compose.onNode(hasText("Rename") and hasClickAction()).performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("Rice, soaked")
            compose.onNode(hasText("Save name") and hasClickAction()).performClick()
            wait(hasText("Rice, soaked") and isHeading())

            compose.onNode(hasContentDescription("More options")).performClick()
            compose.onNode(hasText("Delete clip") and hasClickAction()).performClick()
            wait(hasText("Undo"))
            wait(hasText("Library") and isHeading())
            compose.onNode(hasText("Undo")).performClick()
            wait(hasContentDescription("Rice, soaked", substring = true))
        }
    }

    @Test
    fun `nothing can open the link`() = runTest {
        app.container.settingsRepository.update { it.copy(firstRunDone = true) }
        val id = (app.container.clipRepository.save(link) as SaveResult.Saved).clipId
        ActivityScenario.launch<MainActivity>(MainActivity.openingClip(app, id)).use {
            wait(hasText("Watch in YouTube") and hasClickAction())
            compose.onNode(hasText("Watch in YouTube") and hasClickAction()).performClick()
            wait(hasText("Copy link"))
            compose.onNode(hasText("Copy link")).performClick()
            compose.waitForIdle()
            val copied = app.getSystemService(ClipboardManager::class.java)
            compose.waitUntil { copied.primaryClip != null }
            assertThat(copied.primaryClip!!.getItemAt(0).text).isEqualTo("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
            // TC-OPEN-2: not opened, so not Watching
            assertThat(library().single().watchState).isEqualTo(WatchState.NOT_WATCHED)
        }
    }
}
