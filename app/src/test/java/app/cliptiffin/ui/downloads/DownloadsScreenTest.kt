package app.cliptiffin.ui.downloads

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.testing.rigTest
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** S-06: the rows, their buttons and the notice about notifications. Permission: TC-JOB-13. */
@RunWith(RobolectricTestRunner::class)
class DownloadsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val used = mutableListOf<String>()

    private fun item(
        jobId: Long, state: JobState, code: ErrorCode? = null, retryAt: Long? = null, waitsForWifi: Boolean = false,
        stage: JobStage? = null, quality: VideoQuality? = VideoQuality.P720, type: JobType = JobType.VIDEO, at: Long = 0,
    ) = DownloadItem(
        jobId, jobId, "", null, Platform.YOUTUBE, type, state, stage, quality, waitsForWifi,
        code?.let { AppError(it, retryAtMs = retryAt) }, at,
    )

    private fun row(item: DownloadItem, waitingFor: WaitingFor? = null, slow: Boolean = false, canTryAgain: Boolean = true) =
        DownloadRow(item, waitingFor, slow, canTryAgain)

    private fun show(
        state: DownloadsUiState, mayNotify: Boolean = true, details: Map<Long, String> = emptyMap(), actions: DownloadsActions = actions(),
        percent: Int? = null,
    ) {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                DownloadsScreen(state, { percent }, details, checking = false, mayNotify = mayNotify, actions = actions, padding = PaddingValues())
            }
        }
        compose.waitForIdle()
    }

    private fun actions() = DownloadsActions(
        onMobileData = { used += "mobile $it" },
        onTry = { used += "try $it" },
        onCancel = { used += "cancel $it" },
        onDismiss = { used += "dismiss $it" },
        onCheckNow = { used += "check" },
        onNotificationSettings = { used += "settings" },
        onCloseHint = { used += "close hint" },
        onCopyDetails = { used += "copy $it" },
        onTextHelp = { used += "help $it" },
        onAddText = { used += "add $it" },
        onFreeSpace = { used += "free space" },
    )

    @Test
    fun `TC-JOB-22 a job waiting for an update is under Next, with Check now and no Cancel`() {
        show(DownloadsUiState(listOf(DownloadGroup.NEXT to listOf(row(item(3, JobState.FAILED, ErrorCode.EXTRACTOR_OUTDATED))))))
        compose.onNodeWithText("Video, waiting for an update").assertIsDisplayed()
        compose.onNodeWithText("Check now").performClick()
        assertThat(used).containsExactly("check")
        compose.onAllNodesWithContentDescription("Cancel Video").assertCountEquals(0)
    }

    @Test
    fun `TC-JOB-11 Use mobile data gives the job of that row`() {
        show(DownloadsUiState(listOf(DownloadGroup.NEXT to listOf(row(item(8, JobState.QUEUED, waitsForWifi = true), WaitingFor.WIFI)))))
        compose.onNodeWithText("Video, waiting for Wi-Fi").assertIsDisplayed()
        compose.onNodeWithText("Use mobile data").performClick()
        assertThat(used).containsExactly("mobile 8")
    }

    @Test
    fun `Try again is disabled until its time`() {
        val early = item(4, JobState.FAILED, ErrorCode.RATE_LIMITED, retryAt = 9_000_000L)
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(early, canTryAgain = false)))))
        compose.onNodeWithText("Try again").assertIsNotEnabled()
        compose.onNodeWithText("Needs you").assertIsDisplayed()
    }

    @Test
    fun `Try again is enabled once its time has come`() {
        val ready = item(4, JobState.FAILED, ErrorCode.RATE_LIMITED, retryAt = 9_000_000L)
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(ready, canTryAgain = true)))))
        compose.onNodeWithText("Try again").performClick()
        assertThat(used).containsExactly("try 4")
    }

    @Test
    fun `a failed row can be taken off the list, also before its time`() {
        val early = item(4, JobState.FAILED, ErrorCode.RATE_LIMITED, retryAt = 9_000_000L)
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(early, canTryAgain = false)))))
        compose.onNodeWithContentDescription("off the list", substring = true).performClick()
        assertThat(used).containsExactly("dismiss 4")
    }

    @Test
    fun `a running download has a Cancel, and the slow line under it`() {
        show(
            DownloadsUiState(
                listOf(DownloadGroup.NOW to listOf(row(item(5, JobState.RUNNING, stage = JobStage.FINISHING), slow = true))),
            ),
        )
        compose.onNodeWithContentDescription("Cancel Video").performClick()
        assertThat(used).containsExactly("cancel 5")
        compose.onNodeWithText("Still working. YouTube is slow right now.").assertIsDisplayed()
    }

    @Test
    fun `a finished video says its quality, and has no button`() {
        show(DownloadsUiState(listOf(DownloadGroup.DONE_TODAY to listOf(row(item(6, JobState.DONE, quality = VideoQuality.P720))))))
        compose.onNodeWithText("Video, 720p").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Cancel Video").assertCountEquals(0)
    }

    @Test
    fun `a finished file says its size`() {
        val done = row(item(6, JobState.DONE, type = JobType.AUDIO, quality = null)).copy(sizeBytes = 17_000_000)
        show(DownloadsUiState(listOf(DownloadGroup.DONE_TODAY to listOf(done))))
        compose.onNodeWithText("Audio, 17 MB").assertIsDisplayed()
    }

    @Test
    fun `TalkBack hears the percentage in words, in steps of a quarter`() {
        show(DownloadsUiState(listOf(DownloadGroup.NOW to listOf(row(item(5, JobState.RUNNING, stage = JobStage.DOWNLOADING))))), percent = 62)
        compose.onNodeWithText("Video, 50 percent", substring = true).assertExists()
    }

    @Test
    fun `no groups draws nothing`() {
        show(DownloadsUiState(null))
        compose.onAllNodesWithText("Downloads").assertCountEquals(0)
    }

    @Test
    fun `an empty list shows the empty state`() {
        show(DownloadsUiState(emptyList()))
        compose.onNodeWithText("No downloads yet").assertIsDisplayed()
    }

    @Test
    fun `notifications off, one row, Settings opens them, and it closes for good`() {
        show(DownloadsUiState(emptyList(), hintClosed = false), mayNotify = false)
        compose.onNodeWithText("Turn on notifications to see progress outside the app").assertIsDisplayed()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithContentDescription("Close").performClick()
        assertThat(used).containsExactly("settings", "close hint").inOrder()
    }

    @Test
    fun `notifications on, no row`() {
        show(DownloadsUiState(emptyList(), hintClosed = false), mayNotify = true)
        compose.onAllNodesWithText("Turn on notifications to see progress outside the app").assertCountEquals(0)
    }

    @Test
    fun `TC-JOB-13 Android asks once, and a job queued twice stays queued`() = rigTest { rig ->
        val first = rig.clip(1)
        val second = rig.clip(2)
        rig.jobs.enqueue(first, JobType.VIDEO, VideoQuality.P720)
        var asked = 0
        askForNotifications(rig.settings, granted = false) { asked++ }
        rig.jobs.enqueue(second, JobType.VIDEO, VideoQuality.P720)
        askForNotifications(rig.settings, granted = false) { asked++ }
        assertThat(asked).isEqualTo(1)
        assertThat(rig.db.jobs().queued()).hasSize(2)
    }

    @Test
    fun `no space offers Free up space here, and it opens the storage page`() {
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(item(7, JobState.FAILED, ErrorCode.STORAGE_FULL))))))
        compose.onNodeWithText("Free up space").performClick()
        assertThat(used).containsExactly("free space")
    }

    @Test
    fun `audio is never asked to choose a video quality`() {
        val failed = item(8, JobState.FAILED, ErrorCode.MERGE_FAILED, type = JobType.AUDIO, quality = null)
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(failed)))))
        compose.onAllNodesWithText("Choose quality").assertCountEquals(0)
        compose.onNodeWithText("Try again").performClick()
        assertThat(used).containsExactly("try 8")
    }

    @Test
    fun `TC-RDR-1 a failed text, Finish setup gives the clip id`() {
        // The job is 9, the clip is 7: the button must name the clip.
        val text = DownloadItem(9, 7, "", null, Platform.YOUTUBE, JobType.TRANSCRIPT, JobState.FAILED, null, null, false, AppError(ErrorCode.SERVICE_KEY_NEEDED), 0)
        show(DownloadsUiState(listOf(DownloadGroup.NEEDS_YOU to listOf(row(text)))))
        compose.onNodeWithText("Finish setup").performClick()
        assertThat(used).containsExactly("help 7")
    }
}
