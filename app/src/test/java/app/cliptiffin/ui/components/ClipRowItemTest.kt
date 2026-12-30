package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ClipRowItemTest {

    @get:Rule
    val compose = createComposeRule()

    private val opened = mutableListOf<Long>()
    private val played = mutableListOf<Long>()
    private val held = mutableListOf<Long>()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private fun show(row: ClipRow, meta: String, selected: Boolean = false, actions: List<CustomAccessibilityAction> = emptyList()) = compose.setContent {
        ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
            ClipRowItem(row, meta, { played += it }, { opened += it }, { held += it }, progress = { _: Long, _: JobType -> 62 }, selected = selected, actions = actions)
        }
    }

    @Test
    fun `TC-A11Y-6 a row is one sentence after the other`() {
        show(Samples.redis, "Opened in another app")
        compose.onNodeWithContentDescription(
            "Redis caching patterns you will actually use. Dev Notes. Opened in another app. 18 minutes 6 seconds. " +
                "Video on this phone. Audio on this phone. Text on this phone",
        ).assertExists()
    }

    @Test
    fun `TC-A11Y-6 a working row says steps of 25 percent`() {
        show(Samples.ridge, "YouTube, saved yesterday")
        compose.onNodeWithContentDescription("Video, 50 percent", substring = true).assertExists()
    }

    @Test
    fun `TC-A11Y-6 a failed row says why`() {
        show(Samples.bike, "Opened in Facebook")
        compose.onNodeWithContentDescription("Video failed, Not enough space", substring = true).assertExists()
    }

    @Test
    fun `TC-A11Y-6 a row that can't know the time to try again never says a half sentence`() {
        val slot = Slot(JobType.VIDEO, SlotStatus.FAILED, error = ErrorCode.RATE_LIMITED)
        show(Samples.bike.copy(slots = listOf(slot)), "Opened in Facebook")
        compose.onNodeWithContentDescription("Video failed, Too many requests", substring = true).assertExists()
    }

    @Test
    fun `TC-A11Y-6 a row without details says so, with its actions`() {
        show(Samples.pending.copy(platform = Platform.YOUTUBE), "Getting the title…", selected = true, actions = listOf(CustomAccessibilityAction("Mark as watched") { true }))
        val row = compose.onNodeWithContentDescription("YouTube video. Getting the title").assertIsSelected().fetchSemanticsNode()
        assertThat(row.config[SemanticsActions.CustomActions].map { it.label }).containsExactly("Mark as watched")
        assertThat(row.config[SemanticsActions.OnLongClick].label).isEqualTo("Select")
        assertThat(row.config[SemanticsProperties.ContentDescription]).hasSize(1)
    }

    @Test
    fun `every card is equally high, whatever it holds`() {
        val rows = listOf(Samples.biryani, Samples.ridge, Samples.redis, Samples.pending, Samples.bike, Samples.redis.copy(id = 90, title = "long ".repeat(60), author = "long ".repeat(60)))
        var scale by mutableFloatStateOf(1f)
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(scale)) {
                ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                    Column(Modifier.width(360.dp).verticalScroll(rememberScrollState())) {
                        rows.forEach { row -> ClipRowItem(row, "YouTube, saved today", {}, {}, {}, Modifier.testTag("card")) }
                    }
                }
            }
        }
        listOf(1f, 1.3f).forEach {
            scale = it
            compose.waitForIdle()
            val heights = compose.onAllNodesWithTag("card").fetchSemanticsNodes().map { node -> node.size.height }
            assertThat(heights).hasSize(rows.size)
            assertThat(heights.toSet()).hasSize(1)
        }
    }

    @Test
    fun `the picture plays, the rest opens, holding selects`() {
        show(Samples.redis, "Opened in another app")
        val row = compose.onNodeWithContentDescription("Redis", substring = true)
        row.performClick()
        row.performTouchInput { longClick() }
        row.performTouchInput { down(percentOffset(0.1f, 0.3f)); up() }
        assertThat(opened).containsExactly(4L)
        assertThat(held).containsExactly(4L)
        assertThat(played).containsExactly(4L)
    }
}
