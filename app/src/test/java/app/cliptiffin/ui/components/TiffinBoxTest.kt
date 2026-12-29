package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.ExperimentalComposeRuntimeApi
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TiffinBoxTest {

    @get:Rule
    val compose = createComposeRule()

    private var slots by mutableStateOf(listOf(slot(JobType.VIDEO), slot(JobType.AUDIO), slot(JobType.TRANSCRIPT)))
    private var percent by mutableStateOf<Int?>(null)
    private val taps = mutableListOf<JobType>()
    private val holds = mutableListOf<JobType>()

    private fun slot(type: JobType, status: SlotStatus = SlotStatus.EMPTY, error: ErrorCode? = null, stage: JobStage? = null, unavailable: Boolean = false, finishSetup: Boolean = false) =
        SlotUi(Slot(type, status, error = error), Platform.YOUTUBE, quality = VideoQuality.P720, stage = stage, unavailable = unavailable, finishSetup = finishSetup)

    private fun show(reducedMotion: Boolean = true) = compose.setContent {
        ClipTiffinTheme(darkTheme = false, reducedMotion = reducedMotion) {
            TiffinBox(slots, { percent }, { taps += it }, { holds += it }, Modifier.width(380.dp))
        }
    }

    private fun tapLabel(description: String) =
        compose.onNodeWithContentDescription(description).fetchSemanticsNode().config.getOrNull(SemanticsActions.OnClick)?.label

    @Test
    fun `TC-A11Y-6 each state is said as in the brief`() {
        show()
        fun expect(slot: SlotUi, description: String, label: String?) {
            slots = listOf(slot)
            compose.waitForIdle()
            compose.onNodeWithContentDescription(description).assertIsDisplayed()
            assertWithMessage(description).that(tapLabel(description)).isEqualTo(label)
        }
        expect(slot(JobType.VIDEO), "Video, not on this phone", "Get 720p")
        expect(slot(JobType.AUDIO), "Audio, not on this phone", "Get audio")
        expect(slot(JobType.TRANSCRIPT, finishSetup = true), "Text, not on this phone", "Finish setup")
        expect(slot(JobType.VIDEO, SlotStatus.QUEUED), "Video, waiting", "Show options")
        expect(slot(JobType.VIDEO, SlotStatus.WORKING, stage = JobStage.FETCHING), "Video, 0 percent", "Show options")
        expect(slot(JobType.VIDEO, SlotStatus.STORED), "Video on this phone", "Play")
        expect(slot(JobType.TRANSCRIPT, SlotStatus.STORED), "Text on this phone", "Read")
        expect(slot(JobType.VIDEO, SlotStatus.FAILED, ErrorCode.STORAGE_FULL), "Video failed, Not enough space", null)
        expect(slot(JobType.VIDEO, SlotStatus.FAILED, ErrorCode.LOGIN_REQUIRED, unavailable = true), "Video, not available", null)
    }

    @Test
    fun `a compartment that can't be had is not a button`() {
        slots = listOf(slot(JobType.VIDEO, unavailable = true))
        show()
        val node = compose.onNodeWithContentDescription("Video, not available").fetchSemanticsNode()
        assertThat(hasClickAction().matches(node)).isFalse()
    }

    @Test
    fun `TC-A11Y-2 every compartment is big enough to touch`() {
        show()
        listOf("Video", "Audio", "Text").forEach {
            compose.onNodeWithContentDescription("$it, not on this phone").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(120.dp)
        }
    }

    @Test
    fun `tap and hold say which compartment`() {
        show()
        compose.onNodeWithContentDescription("Audio, not on this phone").performClick()
        compose.onNodeWithContentDescription("Video, not on this phone").performTouchInput { longClick() }
        assertThat(taps).containsExactly(JobType.AUDIO)
        assertThat(holds).containsExactly(JobType.VIDEO)
    }

    /** The performance rule of the whole phase: a percentage changes pixels, not the composition. */
    @OptIn(ExperimentalComposeRuntimeApi::class)
    @Test
    fun `a new percentage composes nothing`() {
        slots = listOf(slot(JobType.VIDEO, SlotStatus.WORKING, stage = JobStage.DOWNLOADING), slot(JobType.AUDIO), slot(JobType.TRANSCRIPT))
        percent = 26
        show(reducedMotion = false)
        compose.waitForIdle()
        fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
        val before = changes()
        for (next in 27..49) {
            percent = next
            compose.waitForIdle()
        }
        assertThat(changes()).isEqualTo(before)
        // At 50 percent TalkBack gets a new text, so exactly here something is composed.
        percent = 50
        compose.waitForIdle()
        assertThat(changes()).isGreaterThan(before)
        compose.onNodeWithContentDescription("Video, 50 percent").assertIsDisplayed()
    }

    @OptIn(ExperimentalComposeRuntimeApi::class)
    @Test
    fun `a new percentage composes no list row`() {
        var shared by mutableStateOf<Int?>(26)
        val row = Samples.ridge
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = false) {
                LazyColumn { items(3) { ClipRowItem(row.copy(id = it.toLong()), "YouTube, saved yesterday", {}, {}, {}, progress = { _, _ -> shared }) } }
            }
        }
        compose.waitForIdle()
        fun changes() = Recomposer.runningRecomposers.value.sumOf { it.changeCount }
        val before = changes()
        for (next in 27..49) {
            shared = next
            compose.waitForIdle()
        }
        assertThat(changes()).isEqualTo(before)
    }

    @Test
    fun `TC-UI-4 being stored ends the same with and without motion`() {
        val done = listOf(slot(JobType.VIDEO, SlotStatus.STORED))
        var reduced by mutableStateOf(false)
        compose.setContent {
            key(reduced) {
                ClipTiffinTheme(darkTheme = false, reducedMotion = reduced) { TiffinBox(slots, { percent }, {}, {}, Modifier.width(380.dp).testTag("box")) }
            }
        }
        val pictures = listOf(false, true).map {
            slots = listOf(slot(JobType.VIDEO, SlotStatus.WORKING, stage = JobStage.DOWNLOADING))
            percent = 90
            reduced = it
            compose.waitForIdle()
            slots = done
            compose.waitForIdle()
            compose.onNodeWithTag("box").captureToImage().toPixelMap().buffer
        }
        assertThat(pictures[0]).isEqualTo(pictures[1])
    }
}
