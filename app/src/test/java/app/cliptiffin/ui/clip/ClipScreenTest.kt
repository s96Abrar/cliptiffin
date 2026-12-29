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
import androidx.compose.ui.test.performScrollTo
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
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.db.MediaFileEntity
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
        onPlay = { asked += "play $it" }, onShare = { asked += "share $it" }, onFreeSpace = { asked += "free space" },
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
    fun `no space offers Free up space and Try again on the clip`() {
        state = failedAudio(ErrorCode.STORAGE_FULL)
        show()
        button("Free up space").performClick()
        button("Try again").assertExists()
        compose.runOnIdle { assertThat(asked).containsExactly("free space") }
    }

    @Test
    fun `no space says how much is missing`() {
        val failed = failedAudio(ErrorCode.STORAGE_FULL)
        state = failed.copy(jobs = failed.jobs.mapValues { (_, job) -> job.copy(error = AppError(ErrorCode.STORAGE_FULL, bytesNeeded = 188_000_000)) })
        show()
        compose.onNodeWithText("Free up 188 MB more to download this.").assertExists()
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

    // --- Text (phase 8, step E) ---

    private val said = mutableListOf<String>()
    private val textActions = ClipActions(
        onGet = { said += "get $it" }, onRead = { said += "read" }, onAddText = { said += "add" }, onTextHelp = { said += "help" },
        onRemoveText = { said += "remove text" }, onRemove = { said += "remove $it" },
    )
    private var textShown = false

    /** The page with [state] as it is when this is called. Once per test: the state changes after that. */
    private fun showText() {
        if (textShown) return
        textShown = true
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { ClipScreen(state, null, 0, textActions) }
        }
    }

    private fun failedText(code: ErrorCode, retryAt: Long? = null, row: ClipRow = Samples.ridge): ClipUiState.Ready {
        val shown = row.copy(slots = Samples.slots(text = SlotStatus.FAILED, error = code))
        val job = DownloadItem(4, shown.id, "", null, shown.platform, JobType.TRANSCRIPT, JobState.FAILED, null, null, false, AppError(code, retryAtMs = retryAt), 0)
        return ready(shown).copy(jobs = mapOf(JobType.TRANSCRIPT to job))
    }

    /** The first node with this text that can be clicked: a button in a notice, or the box's own action. */
    private fun clickable(text: String) = compose.onAllNodes(hasText(text) and hasClickAction())[0]

    @Test
    fun `TC-RDR-1 the stored text box reads`() {
        state = ready(Samples.ridge.copy(slots = Samples.slots(text = SlotStatus.STORED)))
        showText()
        compose.onNodeWithContentDescription("Text on this phone").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("read") }
    }

    @Test
    fun `TC-RDR-1 the empty text box gets the text`() {
        state = ready(Samples.ridge)
        showText()
        compose.onNodeWithContentDescription("Text, not on this phone").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("get TRANSCRIPT") }
    }

    @Test
    fun `TC-RDR-1 a clip that can't be downloaded keeps its text box, and its tap is Add text`() {
        state = ready(Samples.ridge.copy(metaState = MetaState.FAILED), ErrorCode.PRIVATE_OR_REMOVED)
        showText()
        compose.onNodeWithContentDescription("Text, not on this phone").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("add") }
    }

    @Test
    fun `TC-RDR-1 a refused code offers Check code, which opens the sheet`() {
        state = failedText(ErrorCode.SERVICE_KEY_REJECTED)
        showText()
        clickable("Check code").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("help") }
    }

    @Test
    fun `TC-RDR-1 a text that needs its key offers Finish setup, which opens the sheet`() {
        state = failedText(ErrorCode.SERVICE_KEY_NEEDED)
        showText()
        clickable("Finish setup").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("help") }
    }

    @Test
    fun `TC-RDR-1 no speech offers Paste text, a limit waits for its time`() {
        state = failedText(ErrorCode.NO_SPEECH)
        showText()
        clickable("Paste text").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("add") }
        said.clear()
        state = failedText(ErrorCode.SERVICE_LIMIT, retryAt = 60_000)
        compose.waitUntil { compose.onAllNodes(hasText("Try again") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText("Try again") and hasClickAction())[0].assertIsNotEnabled()
        clickable("Paste text").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("add") }
    }

    @Test
    fun `TC-RDR-1 long press on the stored text box, then Remove text asks first`() {
        state = ready(Samples.ridge.copy(slots = Samples.slots(text = SlotStatus.STORED)))
        showText()
        compose.onNodeWithContentDescription("Text on this phone").performTouchInput { longClick() }
        compose.onNodeWithText("Remove text").performClick()
        compose.onNodeWithText("Remove the text?").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.runOnIdle { assertThat(said).isEmpty() }
        compose.onNodeWithContentDescription("Text on this phone").performTouchInput { longClick() }
        compose.onNodeWithText("Remove text").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.runOnIdle { assertThat(said).containsExactly("remove text") }
    }

    @Test
    fun `TC-RDR-1 with finish setup on, the box says so and its tap opens the sheet`() {
        state = ready(Samples.ridge).copy(finishSetup = true)
        showText()
        // The box says "Finish setup" and is read as an empty text.
        compose.onNodeWithText("Finish setup", useUnmergedTree = true).assertExists()
        compose.onNodeWithContentDescription("Text, not on this phone").performScrollTo().performClick()
        compose.runOnIdle { assertThat(said).containsExactly("help") }
    }

    // --- Protected files (phase 9, step B) ---

    private val removed = mutableListOf<MediaKind>()
    private val fileActions = ClipActions(onRemove = { removed += it })

    /** A clip whose video is on this phone, protected or not. */
    private fun storedVideo(protected: Boolean): ClipUiState.Ready {
        val row = Samples.ridge.copy(slots = Samples.slots(video = SlotStatus.STORED))
        val video = MediaFileEntity(
            clipId = row.id, kind = MediaKind.VIDEO, uri = "file:///media/ridge.mp4", inGallery = false, mime = "video/mp4",
            sizeBytes = 188_000_000, isProtected = protected, lastUsedAt = 0, createdAt = 0,
        )
        return ClipUiState.Ready(ClipView(row, "https://example.com/", "https://example.com/", null, emptyMap(), video, null, false), false, false, false, false, false)
    }

    private fun showFiles(new: ClipUiState.Ready) {
        state = new
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { ClipScreen(state, null, 0, fileActions) }
        }
    }

    @Test
    fun `a protected video asks before it goes, from the page's menu`() {
        showFiles(storedVideo(protected = true))
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Remove video, 188 MB").performClick()
        compose.onNodeWithText("Remove a protected file?").assertIsDisplayed()
        compose.onNodeWithText("Remove", substring = false).performClick()
        compose.runOnIdle { assertThat(removed).containsExactly(MediaKind.VIDEO) }
    }

    @Test
    fun `a protected video asks before it goes, from its own box`() {
        showFiles(storedVideo(protected = true))
        compose.onNodeWithContentDescription("Video on this phone").performTouchInput { longClick() }
        compose.onNodeWithText("Remove file").performClick()
        compose.onNodeWithText("Remove a protected file?").assertIsDisplayed()
        compose.onNodeWithText("Remove", substring = false).performClick()
        compose.runOnIdle { assertThat(removed).containsExactly(MediaKind.VIDEO) }
    }

    @Test
    fun `a video that is not protected goes at once`() {
        showFiles(storedVideo(protected = false))
        compose.onNodeWithContentDescription("More options").performClick()
        compose.onNodeWithText("Remove video, 188 MB").performClick()
        compose.onNodeWithText("Remove a protected file?").assertDoesNotExist()
        compose.runOnIdle { assertThat(removed).containsExactly(MediaKind.VIDEO) }
    }
}
