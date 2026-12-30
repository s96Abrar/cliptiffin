package app.cliptiffin.ui.storage

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.R
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.StoredFileRow
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-14. The rules behind the buttons are tested in the ViewModel and on the device; here the words and the asking. */
@RunWith(RobolectricTestRunner::class)
class StorageScreenTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val protectedFile = row(1, clip = 10, title = "Protected talk", size = 188_000_000, protected = true)
    private val plainFile = row(2, clip = 11, title = "Plain talk", size = 52_000_000)
    private val second = row(3, clip = 11, title = "Plain talk", size = 40_000_000, kind = MediaKind.AUDIO)

    private val usage = StorageUsage(videoBytes = 240_000_000, audioBytes = 21_000_000, freeBytes = 9_000_000_000)

    private var state by mutableStateOf(StorageUiState())
    private val calls = mutableListOf<String>()
    private val actions = StorageActions(
        onBack = { calls += "back" },
        onOpen = { calls += "open $it" },
        onRemove = { calls += "remove ${it.mediaId}" },
        onProtect = { file, on -> calls += "protect ${file.mediaId} $on" },
        onRemoveWatched = { calls += "remove watched" },
        onTryAgain = { calls += "try again" },
        onAutomatic = { calls += "automatic $it" },
    )

    /** Shows [new] once; a test that changes it later uses [state] directly. */
    private fun screen(new: StorageUiState) {
        state = new
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { StorageScreen(state, actions) }
        }
    }

    private fun row(
        id: Long, clip: Long, title: String, size: Long, protected: Boolean = false, kind: MediaKind = MediaKind.VIDEO,
    ) = StoredFileRow(
        mediaId = id, clipId = clip, clipTitle = title, platform = Platform.YOUTUBE, savedAt = 0, thumbPath = null, kind = kind,
        sizeBytes = size, isProtected = protected, watchState = WatchState.WATCHED,
    )

    private fun menuOf(index: Int) {
        compose.onAllNodesWithContentDescription(text(R.string.a11y_menu))[index].performClick()
    }

    @Test
    fun `TC-CLN-2 the bulk button asks once and only its red button removes`() {
        screen(StorageUiState(usage, listOf(protectedFile, plainFile, second), watchedClips = 2, watchedFiles = 3, watchedBytes = 100_000_000))
        compose.onNodeWithText("Remove files from 2 watched clips").performClick()
        compose.onNodeWithText("Remove 3 files?").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertThat(calls).isEmpty()
        compose.onNodeWithText("Remove files from 2 watched clips").performClick()
        compose.onNodeWithText("Remove", substring = false).performClick()
        assertThat(calls).containsExactly("remove watched")
    }

    @Test
    fun `no bulk button when nothing is watched`() {
        screen(StorageUiState(usage, listOf(plainFile), watchedClips = 0, watchedFiles = 0))
        compose.onNodeWithText("Remove files from", substring = true).assertDoesNotExist()
    }

    @Test
    fun `TC-CLN-7 the menu of a protected file offers to stop protecting, the other to protect`() {
        screen(StorageUiState(usage, listOf(protectedFile, plainFile), watchedFiles = 0))
        menuOf(0)
        compose.onNodeWithText(text(R.string.action_unprotect)).performClick()
        menuOf(1)
        compose.onNodeWithText(text(R.string.action_protect), substring = false).performClick()
        assertThat(calls).containsExactly("protect 1 false", "protect 2 true").inOrder()
    }

    @Test
    fun `removing a protected file asks first, and cancel removes nothing`() {
        screen(StorageUiState(usage, listOf(protectedFile, plainFile)))
        menuOf(0)
        compose.onNodeWithText(text(R.string.action_remove_file)).performClick()
        compose.onNodeWithText(text(R.string.dlg_protected_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_cancel)).performClick()
        assertThat(calls).isEmpty()
    }

    @Test
    fun `removing a protected file goes on after the question`() {
        screen(StorageUiState(usage, listOf(protectedFile, plainFile)))
        menuOf(0)
        compose.onNodeWithText(text(R.string.action_remove_file)).performClick()
        compose.onNodeWithText("Remove", substring = false).performClick()
        assertThat(calls).containsExactly("remove 1")
    }

    @Test
    fun `removing another file happens at once`() {
        screen(StorageUiState(usage, listOf(protectedFile, plainFile)))
        menuOf(1)
        compose.onNodeWithText(text(R.string.action_remove_file)).performClick()
        compose.onNodeWithText(text(R.string.dlg_protected_title)).assertDoesNotExist()
        assertThat(calls).containsExactly("remove 2")
    }

    @Test
    fun `TC-CLN-3 a file that could not be deleted says so and offers Try again`() {
        screen(StorageUiState(usage, listOf(plainFile), failed = ErrorCode.DELETE_FAILED))
        compose.onNodeWithText(text(R.string.err_delete_failed_title, "")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.action_try_again)).performClick()
        assertThat(calls).containsExactly("try again")
    }

    @Test
    fun `without files there is a title and no switch`() {
        screen(StorageUiState(usage, emptyList()))
        compose.onNodeWithText(text(R.string.store_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.store_auto)).assertDoesNotExist()
    }

    @Test
    fun `TC-SET-3 the size of the text, with files and without, and not when there is none`() {
        var state by mutableStateOf(StorageUiState(usage, listOf(plainFile), textBytes = 35_000))
        compose.setContent { ClipTiffinTheme(darkTheme = false, reducedMotion = true) { StorageScreen(state, StorageActions()) } }
        val line = hasText("Text, about 35 kB")
        compose.onNode(line).assertIsDisplayed()
        state = StorageUiState(usage, emptyList(), textBytes = 35_000)
        compose.onNode(line).assertIsDisplayed()
        state = StorageUiState(usage, listOf(plainFile))
        compose.onNodeWithText(text(R.string.store_text, ""), substring = true).assertDoesNotExist()
    }

    @Test
    fun `TC-CLN-1 no audio, no word about audio`() {
        screen(StorageUiState(StorageUsage(videoBytes = 240_000_000, audioBytes = 0, freeBytes = 9_000_000_000), listOf(plainFile)))
        compose.onNodeWithText(text(R.string.store_video, ""), substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.store_free, ""), substring = true).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.store_audio, ""), substring = true).assertDoesNotExist()
    }

    @Test
    fun `TC-CLN-1 the switch can be switched off with nothing stored`() {
        screen(StorageUiState(usage, emptyList(), rule = CleanupRule.DAYS_7))
        compose.onNodeWithText(text(R.string.store_empty_title)).assertIsDisplayed()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text(R.string.store_auto)))
        compose.onNodeWithText(text(R.string.store_auto)).performClick()
        assertThat(calls).containsExactly("automatic false")
    }

    @Test
    fun `TC-CLN-1 the switch is not offered with nothing stored while it is off`() {
        screen(StorageUiState(usage, emptyList(), rule = CleanupRule.OFF))
        compose.onNodeWithText(text(R.string.store_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.store_auto)).assertDoesNotExist()
    }

    @Test
    fun `the switch shows the rule and asks for the change`() {
        screen(StorageUiState(usage, listOf(plainFile), rule = CleanupRule.OFF))
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text(R.string.store_auto)))
        compose.onNodeWithText(text(R.string.store_auto)).performClick()
        assertThat(calls).containsExactly("automatic true")
    }

    @Test
    fun `CleanupQuestionDialog answers with remove them too, only from now on, or nothing`() {
        val answers = mutableListOf<Boolean?>()
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                CleanupQuestionDialog(CleanupQuestion(files = 2, bytes = 300_000_000)) { answers += it }
            }
        }
        compose.onNodeWithText(text(R.string.dlg_auto_all)).performClick()
        compose.onNodeWithText(text(R.string.dlg_auto_new)).performClick()
        assertThat(answers).containsExactly(true, false).inOrder()
    }
}
