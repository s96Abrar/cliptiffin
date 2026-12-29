package app.cliptiffin.ui.clip

import android.text.format.Formatter
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-05: which rows, which sizes, which choice at first, and what "Get video" hands over. */
@RunWith(RobolectricTestRunner::class)
class QualitySheetTest {

    @get:Rule
    val compose = createComposeRule()

    private val got = mutableListOf<Pair<VideoQuality, Boolean>>()
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun show(platform: Platform, sizes: Map<VideoQuality, Long> = emptyMap(), saved: VideoQuality? = null) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                QualityBody(platform, sizes, saved) { quality, keep -> got += quality to keep }
            }
        }
        compose.waitForIdle()
    }

    private fun about(bytes: Long) = "About " + Formatter.formatShortFileSize(context, bytes)

    @Test
    fun `TC-SEL-1 sizes known, only the rows the video has, each with its size`() {
        show(Platform.YOUTUBE, mapOf(VideoQuality.P720 to 90_000_000L, VideoQuality.BEST to 200_000_000L))
        compose.onNodeWithText("720p").assertIsDisplayed()
        compose.onNodeWithText("Best (1080p)").assertIsDisplayed()
        compose.onAllNodesWithText("480p").assertCountEquals(0)
        compose.onAllNodesWithText("Data saver (360p)").assertCountEquals(0)
        compose.onNodeWithText(about(90_000_000L)).assertIsDisplayed()
        compose.onNodeWithText(about(200_000_000L)).assertIsDisplayed()
    }

    @Test
    fun `TC-SEL-1 the sheet is titled Video quality, the walk opens it from an empty box`() {
        show(Platform.YOUTUBE)
        compose.onNodeWithText("Video quality").assertIsDisplayed()
    }

    @Test
    fun `TC-SEL-1 no size known, every row and none has a size`() {
        show(Platform.YOUTUBE)
        listOf("Best (1080p)", "720p", "480p", "Data saver (360p)").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onAllNodesWithText("About", substring = true).assertCountEquals(0)
    }

    @Test
    fun `TC-SEL-1 Facebook has two rows, Better and Smaller`() {
        show(Platform.FACEBOOK)
        compose.onNodeWithText("Better").assertIsDisplayed()
        compose.onNodeWithText("Smaller").assertIsDisplayed()
        compose.onAllNodesWithText("720p").assertCountEquals(0)
    }

    @Test
    fun `TC-SEL-1 the saved quality is chosen at first and the switch is on`() {
        show(Platform.YOUTUBE, saved = VideoQuality.P480)
        compose.onNodeWithText("Get video").performClick()
        assertThat(got).containsExactly(VideoQuality.P480 to true)
    }

    @Test
    fun `TC-SEL-1 no saved quality, the default is chosen`() {
        show(Platform.YOUTUBE)
        compose.onNodeWithText("Get video").performClick()
        assertThat(got).containsExactly(VideoQuality.P720 to true)
    }

    @Test
    fun `TC-SEL-1 the default row left out, the first row is chosen`() {
        show(Platform.YOUTUBE, mapOf(VideoQuality.BEST to 1L))
        compose.onNodeWithText("Get video").performClick()
        assertThat(got).containsExactly(VideoQuality.BEST to true)
    }

    @Test
    fun `TC-SEL-1 the switch off means the choice is not remembered`() {
        show(Platform.YOUTUBE, saved = VideoQuality.P720)
        compose.onNodeWithText("Use this every time").performClick()
        compose.onNodeWithText("Get video").performClick()
        assertThat(got).containsExactly(VideoQuality.P720 to false)
    }

    @Test
    fun `TC-SEL-1 a tap on another row chooses it`() {
        show(Platform.YOUTUBE, saved = VideoQuality.P720)
        compose.onNodeWithText("480p").performClick()
        compose.onNodeWithText("Get video").performClick()
        assertThat(got).containsExactly(VideoQuality.P480 to true)
    }
}
