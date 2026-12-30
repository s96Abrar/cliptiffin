package app.cliptiffin.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performScrollTo
import app.cliptiffin.Look
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.clip.ClipActions
import app.cliptiffin.ui.clip.ClipScreen
import app.cliptiffin.ui.clip.ClipUiState
import app.cliptiffin.ui.clip.QualityBody
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.downloads.DownloadGroup
import app.cliptiffin.ui.downloads.DownloadRow
import app.cliptiffin.ui.downloads.DownloadsActions
import app.cliptiffin.ui.downloads.DownloadsScreen
import app.cliptiffin.ui.downloads.DownloadsUiState
import app.cliptiffin.ui.theme.ClipTiffinTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Every state of the phase 6 screens as a picture (TC-UI-1): the tiffin box on S-03, the quality sheet S-05 and the
 * downloads list S-06. Look at each one next to docs/design/mockups.png before recording it.
 */
@RunWith(RobolectricTestRunner::class)
class Phase6PicturesTest {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    private val lightAndDark = listOf(Look.LIGHT, Look.DARK)
    private val hour = 3_600_000L
    private val now = 1_767_708_000_000L

    // --- The clip's box ---

    private val base = Samples.ridge.copy(metaState = MetaState.PENDING)

    private fun row(video: SlotStatus = SlotStatus.EMPTY, audio: SlotStatus = SlotStatus.EMPTY, error: ErrorCode? = null, metaState: MetaState = MetaState.PENDING) =
        base.copy(metaState = metaState, slots = Samples.slots(video, audio, error = error))

    private fun job(type: JobType, state: JobState, stage: JobStage? = null, error: AppError? = null, waitsForWifi: Boolean = false) = DownloadItem(
        if (type == JobType.VIDEO) 1 else 2, 1, "", null, Platform.YOUTUBE, type, state, stage, VideoQuality.P720, waitsForWifi, error, now,
    )

    private fun ready(
        row: ClipRow,
        jobs: Map<JobType, DownloadItem> = emptyMap(),
        waiting: Map<JobType, WaitingFor> = emptyMap(),
        hint: Boolean = false,
        slow: Boolean = false,
        video: MediaFileEntity? = null,
        metaError: ErrorCode? = null,
    ) = ClipUiState.Ready(
        ClipView(row, "https://example.com/", "https://example.com/", metaError, emptyMap(), video, null, false),
        askFinished = false, showSlotHint = hint, offline = false, slow = slow, finishSetup = false,
        jobs = jobs, waiting = waiting, quality = VideoQuality.P720, autoUpdate = true,
    )

    private fun clip(name: String, state: ClipUiState.Ready, percent: Int? = null, looks: List<Look> = Look.everywhere) = compose.matchesLooks(name, looks) {
        Box(Modifier.fillMaxSize()) {
            ClipScreen(state, null, now, ClipActions(), percent = { percent }, hasDetails = { false })
        }
    }

    @Test
    fun `TC-UI-1 box empty, with the first-use hint`() = clip("box-empty", ready(row(), hint = true))

    @Test
    fun `TC-UI-1 box waiting its turn`() = clip(
        "box-waiting",
        ready(row(video = SlotStatus.QUEUED), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.QUEUED))),
        looks = lightAndDark,
    )

    @Test
    fun `TC-UI-1 box waiting for Wi-Fi`() = clip(
        "box-wifi",
        ready(row(video = SlotStatus.QUEUED), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.QUEUED, waitsForWifi = true)), waiting = mapOf(JobType.VIDEO to WaitingFor.WIFI)),
        looks = lightAndDark,
    )

    @Test
    fun `TC-UI-1 box waiting for internet`() = clip(
        "box-internet",
        ready(row(video = SlotStatus.QUEUED), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.QUEUED)), waiting = mapOf(JobType.VIDEO to WaitingFor.INTERNET)),
        looks = lightAndDark,
    )

    @Test
    fun `TC-UI-1 box starting`() = clip("box-starting", ready(row(video = SlotStatus.WORKING), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.RUNNING, JobStage.FETCHING))))

    @Test
    fun `TC-UI-1 box at 62 percent`() = clip("box-62", ready(row(video = SlotStatus.WORKING), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.RUNNING, JobStage.DOWNLOADING))), percent = 62)

    @Test
    fun `TC-UI-1 box almost done`() = clip("box-almost", ready(row(video = SlotStatus.WORKING), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.RUNNING, JobStage.FINISHING))), percent = 99)

    @Test
    fun `TC-UI-1 box stored and protected`() = clip(
        "box-stored",
        ready(row(video = SlotStatus.STORED).let { it.copy(slots = it.slots.map { slot -> if (slot.status == SlotStatus.STORED) slot.copy(sizeBytes = 188_000_000) else slot }) }, video = MediaFileEntity(clipId = 1, kind = MediaKind.VIDEO, uri = "content://sample/1", inGallery = true, mime = "video/mp4", sizeBytes = 188_000_000, lastUsedAt = 0, createdAt = 0, isProtected = true)),
    )

    @Test
    fun `TC-UI-1 box failed, with its notice and a Try again that waits`() = clip(
        "box-failed",
        ready(
            row(video = SlotStatus.FAILED, error = ErrorCode.RATE_LIMITED),
            mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.FAILED, error = AppError(ErrorCode.RATE_LIMITED, retryAtMs = now + hour))),
        ),
    )

    @Test
    fun `TC-UI-1 box slow`() = clip("box-slow", ready(row(video = SlotStatus.WORKING), mapOf(JobType.VIDEO to job(JobType.VIDEO, JobState.RUNNING, JobStage.DOWNLOADING)), slow = true), percent = 20)

    @Test
    fun `TC-UI-1 box with the sign-in notice and two boxes not available`() = clip(
        "box-not-available",
        ready(row(metaState = MetaState.FAILED), metaError = ErrorCode.LOGIN_REQUIRED),
    )

    // --- S-05 ---

    private fun quality(name: String, platform: Platform, sizes: Map<VideoQuality, Long>, saved: VideoQuality?, looks: List<Look> = Look.everywhere) =
        compose.matchesLooks(name, looks, sheet = true) { QualityBody(platform, sizes, saved) { _, _ -> } }

    @Test
    fun `TC-UI-1 quality with sizes`() = quality(
        "quality-sizes", Platform.YOUTUBE,
        mapOf(VideoQuality.BEST to 412_000_000L, VideoQuality.P720 to 188_000_000L, VideoQuality.DATA_SAVER to 31_000_000L),
        VideoQuality.P720,
    )

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 quality with sizes on its side`() = quality(
        "quality-sizes-landscape", Platform.YOUTUBE,
        mapOf(VideoQuality.BEST to 412_000_000L, VideoQuality.P720 to 188_000_000L, VideoQuality.DATA_SAVER to 31_000_000L),
        VideoQuality.P720, looks = listOf(Look.LARGE_TEXT),
    )

    @Test
    @Config(qualifiers = "w640dp-h360dp-land")
    fun `TC-UI-1 quality on a small landscape screen reaches Get video`() {
        compose.setContent {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) {
                QualityBody(Platform.YOUTUBE, mapOf(VideoQuality.BEST to 412_000_000L, VideoQuality.P720 to 188_000_000L, VideoQuality.DATA_SAVER to 31_000_000L), VideoQuality.P720) { _, _ -> }
            }
        }
        // The button sits below the scrolling part of the sheet, so it is always shown: it is only checked to be on screen.
        compose.onNode(hasText("Get video") and hasClickAction()).assertIsDisplayed()
    }

    @Test
    fun `TC-UI-1 quality without sizes`() = quality("quality-none", Platform.YOUTUBE, emptyMap(), null)

    @Test
    fun `TC-UI-1 quality for Facebook`() = quality("quality-facebook", Platform.FACEBOOK, emptyMap(), null)

    // --- S-06 ---

    private fun dl(
        jobId: Long, type: JobType, state: JobState, stage: JobStage? = null, quality: VideoQuality? = VideoQuality.P720,
        error: AppError? = null, wifi: Boolean = false,
    ) = DownloadItem(jobId, jobId, "Clip $jobId", null, Platform.YOUTUBE, type, state, stage, quality, wifi, error, now)

    private fun downloads(
        name: String, groups: List<Pair<DownloadGroup, List<DownloadRow>>>?, percent: Int? = null, mayNotify: Boolean = true, hintClosed: Boolean = true,
        looks: List<Look> = Look.everywhere,
    ) =
        compose.matchesLooks(name, looks) {
            DownloadsScreen(
                DownloadsUiState(groups, hintClosed), progress = { percent }, details = emptyMap(), checking = false,
                mayNotify = mayNotify, actions = DownloadsActions(), padding = PaddingValues(),
            )
        }

    @Test
    fun `TC-UI-1 downloads, empty`() = downloads("downloads-empty", emptyList())

    private fun nowGroups() = listOf(
        DownloadGroup.NOW to listOf(
            DownloadRow(dl(1, JobType.VIDEO, JobState.RUNNING, JobStage.DOWNLOADING), null, isSlow = false, canTryAgain = true),
            DownloadRow(dl(2, JobType.AUDIO, JobState.RUNNING, JobStage.FETCHING, quality = null), null, isSlow = true, canTryAgain = true),
        ),
    )

    @Test
    fun `TC-UI-1 downloads, now`() = downloads("downloads-now", nowGroups(), percent = 62)

    @Test
    @Config(qualifiers = "+land")
    fun `TC-UI-1 downloads, now, on its side`() = downloads("downloads-now-landscape", nowGroups(), percent = 62, looks = listOf(Look.LARGE_TEXT))

    @Test
    @Config(qualifiers = "w840dp-h900dp-land")
    fun `TC-UI-1 downloads on a wide window, the rows side by side`() = downloads(
        "downloads-wide",
        listOf(
            DownloadGroup.NOW to listOf(
                DownloadRow(dl(1, JobType.VIDEO, JobState.RUNNING, JobStage.DOWNLOADING), null, isSlow = false, canTryAgain = true),
                DownloadRow(dl(2, JobType.AUDIO, JobState.RUNNING, JobStage.FETCHING, quality = null), null, isSlow = true, canTryAgain = true),
            ),
            DownloadGroup.NEXT to listOf(
                DownloadRow(dl(3, JobType.VIDEO, JobState.QUEUED), WaitingFor.TURN, isSlow = false, canTryAgain = true),
                DownloadRow(dl(4, JobType.VIDEO, JobState.QUEUED, wifi = true), WaitingFor.WIFI, isSlow = false, canTryAgain = true),
            ),
        ),
        percent = 62,
        looks = listOf(Look.LIGHT),
    )

    @Test
    fun `TC-UI-1 downloads, next`() = downloads(
        "downloads-next",
        listOf(
            DownloadGroup.NEXT to listOf(
                DownloadRow(dl(3, JobType.VIDEO, JobState.QUEUED), WaitingFor.TURN, isSlow = false, canTryAgain = true),
                DownloadRow(dl(4, JobType.VIDEO, JobState.QUEUED, wifi = true), WaitingFor.WIFI, isSlow = false, canTryAgain = true),
                DownloadRow(dl(5, JobType.AUDIO, JobState.QUEUED, quality = null), WaitingFor.INTERNET, isSlow = false, canTryAgain = true),
                DownloadRow(dl(6, JobType.VIDEO, JobState.FAILED, error = AppError(ErrorCode.EXTRACTOR_OUTDATED)), null, isSlow = false, canTryAgain = true),
            ),
        ),
    )

    @Test
    fun `TC-UI-1 downloads, needs you, done today and the notice`() = downloads(
        "downloads-needs-you",
        listOf(
            DownloadGroup.NEEDS_YOU to listOf(
                DownloadRow(
                    dl(7, JobType.VIDEO, JobState.FAILED, error = AppError(ErrorCode.RATE_LIMITED, retryAtMs = now + hour)), null, isSlow = false, canTryAgain = false,
                ),
                DownloadRow(dl(8, JobType.VIDEO, JobState.FAILED, quality = VideoQuality.P480, error = AppError(ErrorCode.FORMAT_UNAVAILABLE)), null, isSlow = false, canTryAgain = true),
            ),
            DownloadGroup.DONE_TODAY to listOf(
                DownloadRow(dl(9, JobType.VIDEO, JobState.DONE, quality = VideoQuality.BEST), null, isSlow = false, canTryAgain = true, sizeBytes = 188_000_000),
                DownloadRow(dl(10, JobType.AUDIO, JobState.DONE, quality = null), null, isSlow = false, canTryAgain = true),
            ),
        ),
        mayNotify = false, hintClosed = false,
    )
}
