package app.cliptiffin.ui.clip

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import app.cliptiffin.core.AppError
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.core.JobStage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class ClipScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val asked = mutableListOf<String>()
    private val actions = ClipActions(
        { asked += "back" }, { asked += "watch" }, { asked += "$it" }, { asked += "finished $it" }, { asked += "rename" }, { asked += "copy" }, { asked += "check" }, { asked += "delete" },
        onPlay = { asked += "play $it" }, onShare = { asked += "share $it" },
    )
    private var state by mutableStateOf<ClipUiState>(ClipUiState.Loading)

    private fun ready(row: ClipRow, error: ErrorCode? = null, ask: Boolean = false) =
        ClipUiState.Ready(ClipView(row, "https://example.com/", "https://example.com/", error, emptyMap(), null, null, false), ask, false, false, false, false)

    private fun show(known: ClipRow? = null) = compose.setContent {
        ClipTiffinTheme(darkTheme = false, reducedMotion = true) { ClipScreen(state, known, 0, actions) }
    }

    private fun button(text: String) = compose.onNode(hasText(text) and hasClickAction())

    @Test
    fun `picture and title are there before the clip is read`() {
        show(Samples.ridge)
        compose.onNodeWithText("Three days walking the ridge trail").assertIsDisplayed()
        compose.onNodeWithContentDescription("Watch in YouTube").assertIsDisplayed()
        compose.onAllNodesWithText("Watching").assertCountEquals(0)
    }

    @Test
    fun `everything on the page does its work`() {
        state = ready(Samples.ridge)
        show()
        compose.onNodeWithContentDescription("Watch in YouTube").performClick()
        button("Watch in YouTube").performClick()
        button("Watched").performClick()
        listOf("Rename", "Copy link", "Delete clip").forEach {
            compose.onNodeWithContentDescription("More options").performClick()
            compose.onAllNodesWithText("Try details again").assertCountEquals(0)
            button(it).performClick()
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("watch", "watch", "WATCHED", "rename", "copy", "delete", "back").inOrder() }
    }

    @Test
    fun `a problem the owner can do something about`() {
        state = ready(Samples.khichuri.copy(metaState = MetaState.FAILED), ErrorCode.LOGIN_REQUIRED)
        show()
        button("Check again").performClick()
        compose.onNodeWithContentDescription("More options").performClick()
        button("Try details again").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("check", "check").inOrder() }
        compose.runOnIdle { state = ready(Samples.khichuri.copy(metaState = MetaState.FAILED), ErrorCode.UNKNOWN) }
        compose.onAllNodesWithText("Check again").assertCountEquals(0)
    }

    /** Coming back from the player to a page that is longer than the screen. */
    @Test
    @Config(qualifiers = "w400dp-h500dp-port")
    fun `the finished card comes into view by itself`() {
        state = ready(Samples.ridge)
        show()
        compose.runOnIdle { state = ready(Samples.ridge, ask = true) }
        compose.waitForIdle()
        val end = button("Not yet").getUnclippedBoundsInRoot().bottom
        assertThat(end.value).isAtMost(500f - 16f)
        assertThat(end.value).isAtLeast(400f)
    }

    @Test
    fun `the finished card stands where the status was`() {
        state = ready(Samples.train, ask = true)
        show()
        compose.onAllNodesWithText("Not watched").assertCountEquals(0)
        button("Not yet").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("finished false") }
    }

    @Test
    fun `nothing stored, so Watch is the only main button`() {
        state = ready(Samples.ridge)
        show()
        compose.onAllNodes(hasText("Play") and hasClickAction()).assertCountEquals(0)
        compose.onNodeWithContentDescription("Watch in YouTube").assertIsDisplayed()
    }

    @Test
    fun `video stored and not started, Play then Watch in YouTube`() {
        state = ready(Samples.redis.copy(positionMs = 0))
        show()
        compose.onNodeWithContentDescription("Play").assertIsDisplayed()
        // The first "Play" in the tree is the main button: the stored box below it says "Play" too.
        compose.onAllNodes(hasText("Play") and hasClickAction())[0].performClick()
        button("Watch in YouTube").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("play false", "watch").inOrder() }
    }

    /** A place kept from an older version of the app is nobody's to go on from: another app plays the file. */
    @Test
    fun `an old place changes nothing, the picture and the button both say Play`() {
        state = ready(Samples.redis)
        show()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onAllNodes(hasText("Play") and hasClickAction())[0].performClick()
        compose.onAllNodesWithText("Resume", substring = true).assertCountEquals(0)
        compose.runOnIdle { assertThat(asked).containsExactly("play false", "play false").inOrder() }
    }

    @Test
    fun `a tap on a stored audio box plays the sound`() {
        state = ready(Samples.ridge.copy(slots = Samples.slots(audio = SlotStatus.STORED)))
        show()
        compose.onNodeWithContentDescription("Audio on this phone").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("play true") }
    }

    @Test
    fun `a long press on a stored video box offers Share for the video`() {
        state = ready(Samples.redis.copy(positionMs = 0))
        show()
        compose.onNodeWithContentDescription("Video on this phone").performTouchInput { longClick() }
        button("Share").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("share VIDEO") }
    }

    @Test
    fun `Share at the top opens the sheet with the link chosen`() {
        state = ready(Samples.ridge)
        show()
        compose.onNodeWithContentDescription("Share").performClick()
        compose.runOnIdle { assertThat(asked).containsExactly("share null") }
    }

    @Test
    fun `TC-A11Y-2 everything is large enough to touch`() {
        state = ready(Samples.khichuri.copy(metaState = MetaState.FAILED), ErrorCode.PRIVATE_OR_REMOVED)
        show()
        val clickable = compose.onAllNodes(hasClickAction())
        repeat(clickable.fetchSemanticsNodes().size) { clickable[it].assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp) }
        compose.onAllNodesWithContentDescription("Back").assertCountEquals(1)
    }

    @Test
    fun `TC-REN-2 rename and the original name`() {
        val names = mutableListOf<String?>()
        compose.setContent { ClipTiffinTheme(darkTheme = false, reducedMotion = true) { RenameBody("Rice") { names += it } } }
        compose.onNodeWithText("Rice").performTextReplacement(" ")
        compose.onNodeWithText("Save name").performClick()
        compose.onNodeWithText(" ").performTextReplacement("Lunch\nidea")
        compose.onNodeWithText("Save name").performClick()
        compose.onNodeWithText("Use the original name").performClick()
        compose.runOnIdle { assertThat(names).containsExactly("Lunch idea", null).inOrder() }
    }

    @Test
    fun `TC-DEL-5 the question says the size, the gallery and what is protected`() {
        val answers = mutableListOf<Boolean>()
        compose.setContent { ClipTiffinTheme(darkTheme = false, reducedMotion = true) { DeleteDialog(DeleteQuestion(listOf(1), 212_000_000, true), "212 MB") { answers += it } } }
        compose.onNodeWithText("Delete this clip?").assertIsDisplayed()
        compose.onNodeWithText("also from your gallery. That frees 212 MB.", substring = true).assertIsDisplayed()
        compose.onNodeWithText("protected", substring = true).assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
        compose.onNodeWithText("Delete clip").performClick()
        compose.runOnIdle { assertThat(answers).containsExactly(true) }
    }

    private fun failedAudio(code: ErrorCode, retryAt: Long? = null): ClipUiState.Ready {
        val row = Samples.ridge.copy(slots = Samples.slots(audio = SlotStatus.FAILED, error = code))
        val job = DownloadItem(3, row.id, "", null, row.platform, JobType.AUDIO, JobState.FAILED, null, null, false, AppError(code, retryAtMs = retryAt), 0)
        return ready(row).copy(jobs = mapOf(JobType.AUDIO to job))
    }

    @Test
    fun `no space can be tried again from the clip`() {
        state = failedAudio(ErrorCode.STORAGE_FULL)
        show()
        button("Try again").assertExists()
    }

    @Test
    fun `Try again wakes up when its time comes, with the clip still open`() {
        state = failedAudio(ErrorCode.RATE_LIMITED, retryAt = 60_000)
        show()
        button("Try again").assertIsNotEnabled()
        compose.mainClock.advanceTimeBy(61_000)
        button("Try again").assertIsEnabled()
    }

    @Test
    fun `each box shows the percentage of its own job`() {
        val row = Samples.ridge.copy(slots = Samples.slots(video = SlotStatus.QUEUED, audio = SlotStatus.WORKING))
        fun job(id: Long, type: JobType, running: JobState, stage: JobStage?) = type to DownloadItem(id, row.id, "", null, row.platform, type, running, stage, null, false, null, 0)
        state = ready(row).copy(jobs = mapOf(job(1, JobType.VIDEO, JobState.QUEUED, null), job(2, JobType.AUDIO, JobState.RUNNING, JobStage.DOWNLOADING)))
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { ClipScreen(state, null, 0, actions, percent = { if (it == 2L) 62 else null }) }
        }
        compose.onNodeWithContentDescription("Audio, 50 percent").assertExists()
    }
}
