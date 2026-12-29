package app.cliptiffin

import android.content.Intent
import android.net.Uri
import android.os.Parcel
import android.os.Parcelable
import android.os.SystemClock
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.share.SaveCopiedActivity
import app.cliptiffin.share.ShareReceiverActivity
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.savePhoneScreenshot
import app.cliptiffin.testing.savePhoneText
import app.cliptiffin.testing.wait
import com.google.common.truth.Truth.assertThat
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** What the owner does most: share a link, see "Saved", open it. The pictures go to ui-screens. */
@RunWith(AndroidJUnit4::class)
class ShareFlowTest {

    @get:Rule(order = 0)
    val clean = CleanApp()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private fun share(change: Intent.() -> Unit) = Intent(clean.app, ShareReceiverActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").apply(change)
    private fun link(id: String) = share { putExtra(Intent.EXTRA_TEXT, "https://youtu.be/$id") }
    private suspend fun library() = clean.app.container.clipRepository.library(LibraryFilter(LibraryTab.ALL)).first()

    @Test
    fun shareRenameAndOpen() = runTest {
        clean.firstRun(done = true)
        ActivityScenario.launch<ShareReceiverActivity>(link("dQw4w9WgXcQ")).use {
            compose.wait(hasContentDescription("Saved. YouTube video"))
            savePhoneScreenshot("share-1-saved")
            compose.onNode(hasText("Add a name") and hasClickAction()).performClick()
            compose.onNode(hasSetTextAction()).performTextReplacement("How to soak rice")
            compose.waitForIdle()
            savePhoneScreenshot("share-2-name")
            compose.onNode(hasText("Save name") and hasClickAction()).performClick()
            compose.wait(hasContentDescription("Saved. How to soak rice"))
            compose.onNode(hasText("Open") and hasClickAction()).performClick()
            compose.wait(hasContentDescription("Watch in YouTube"))
            savePhoneScreenshot("share-3-clip")
        }
        ActivityScenario.launch<ShareReceiverActivity>(link("dQw4w9WgXcQ")).use {
            compose.wait(hasContentDescription("Already saved. How to soak rice"))
            savePhoneScreenshot("share-4-already-saved")
        }
        assertThat(library()).hasSize(1)
    }

    /** An object of a class the receiver doesn't have: reading any extra of such an intent can throw. */
    class Unknown : Parcelable {
        override fun describeContents() = 0
        override fun writeToParcel(to: Parcel, flags: Int) = to.writeString("x")
    }

    @Test
    fun TC_SEC_3_hostile_extras_are_ignored() = runTest {
        listOf(
            share { putExtra(Intent.EXTRA_TEXT, Unknown()) },
            share { putExtra(Intent.EXTRA_TEXT, 5L) },
            share { putExtra(Intent.EXTRA_STREAM, Uri.parse("content://app.cliptiffin/x")) },
            share { data = Uri.parse("https://youtu.be/dQw4w9WgXcQ") },
        ).forEach { intent ->
            ActivityScenario.launch<ShareReceiverActivity>(intent).use { compose.wait(hasText("No link in that share")) }
        }
        savePhoneScreenshot("share-5-no-link")
        assertThat(library()).isEmpty()
    }

    @Test
    fun TC_SAVE_11_the_shortcut_is_there_and_not_open_to_others() {
        val packages = clean.app.packageManager
        assertThat(packages.getActivityInfo(android.content.ComponentName(clean.app, SaveCopiedActivity::class.java), 0).exported).isFalse()
        val shortcuts = clean.app.getSystemService(android.content.pm.ShortcutManager::class.java).manifestShortcuts
        assertThat(shortcuts.single().intent!!.component!!.className).isEqualTo(SaveCopiedActivity::class.java.name)
        assertThat(shortcuts.single().intent!!.component!!.packageName).isEqualTo(clean.app.packageName)
        // Nothing was copied by this test, so any of the two answers is right; it must not crash.
        ActivityScenario.launch<SaveCopiedActivity>(Intent(clean.app, SaveCopiedActivity::class.java).setAction("app.cliptiffin.SAVE_COPIED")).use {
            compose.wait(hasText("No link copied. Copy one, then try again.") or hasContentDescription("Saved", substring = true))
        }
    }

    /**
     * 20 shares. The slowest but one is what the budget is about: 1,000 ms. An emulator's time is reported, not judged
     * (TRD section 13); the owner measures on the phone.
     */
    @Test
    fun TC_PERF_1_saved_within_a_second() = runTest(timeout = 3.minutes) { // a slow emulator needs over a minute for 20
        val times = (10..29).map { n ->
            val start = SystemClock.elapsedRealtime()
            ActivityScenario.launch<ShareReceiverActivity>(link("aaaaaaaaa$n")).use {
                clean.app.container.clipRepository.counts().first { it[LibraryTab.ALL] == n - 9 }
                SystemClock.elapsedRealtime() - start
            }
        }.sorted()
        assertThat(library()).hasSize(20)
        savePhoneText("perf-share", "share to saved, 19 of 20 within ${times[18]} ms; all: $times")
    }
}
