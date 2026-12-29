package app.cliptiffin

import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.AppError
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.Clock
import app.cliptiffin.core.DownloadKind
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.Ready
import app.cliptiffin.core.RetryPolicy
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeNetwork
import com.google.common.truth.Truth.assertThat
import kotlin.enums.EnumEntries
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Test

/** Uses every type of TRD section 5 once. Each later step adds its own types here. */
class ContractsTest {

    @Test
    fun `TC-CON-1 outcome and error`() {
        val ok: Outcome<Int> = Outcome.Ok(1)
        val err: Outcome<Int> = Outcome.Err(
            AppError(ErrorCode.STORAGE_FULL, detail = "redacted", retryAtMs = 5, bytesNeeded = 7),
        )

        assertThat(listOf(ok, err).map(::describe)).containsExactly("1", "STORAGE_FULL redacted 5 7").inOrder()
        assertThat(AppError(ErrorCode.OFFLINE)).isEqualTo(AppError(ErrorCode.OFFLINE, null, null, null))
    }

    @Test
    fun `TC-CON-1 retry policy of every error`() {
        val byPolicy = ErrorCode.entries.groupBy({ it.retry }, { it.name })

        assertThat(byPolicy).containsExactly(
            RetryPolicy.AUTO, listOf("OFFLINE"),
            RetryPolicy.LATER, listOf("BOT_CHECK", "RATE_LIMITED", "LIVE_NOT_SUPPORTED", "SERVICE_LIMIT"),
            RetryPolicy.AFTER_FIX, listOf("STORAGE_FULL", "SERVICE_KEY_NEEDED", "SERVICE_KEY_REJECTED"),
            RetryPolicy.UPDATE_ENGINE, listOf("FORMAT_UNAVAILABLE", "EXTRACTOR_OUTDATED"),
            RetryPolicy.MANUAL,
            listOf("ENGINE_NOT_READY", "MERGE_FAILED", "TRANSCRIBE_FAILED", "DELETE_FAILED", "CANCELLED", "UNKNOWN"),
            RetryPolicy.NEVER,
            listOf(
                "NO_LINK", "UNSUPPORTED_SITE", "NOT_A_VIDEO", "LOGIN_REQUIRED", "PRIVATE_OR_REMOVED",
                "AGE_RESTRICTED", "GEO_BLOCKED", "TOO_LONG", "NO_SPEECH", "BAD_FILE", "BAD_LIBRARY_FILE",
            ),
        )
    }

    @Test
    fun `TC-CON-1 names stored in the database`() {
        assertThat(names(Platform.entries)).isEqualTo("YOUTUBE FACEBOOK")
        assertThat(names(MediaKind.entries)).isEqualTo("VIDEO AUDIO")
        assertThat(names(DownloadKind.entries)).isEqualTo("VIDEO AUDIO SPEECH")
        assertThat(names(VideoQuality.entries)).isEqualTo("BEST P720 P480 DATA_SAVER")
        assertThat(names(JobType.entries)).isEqualTo("VIDEO AUDIO TRANSCRIPT")
        assertThat(names(JobState.entries)).isEqualTo("QUEUED RUNNING DONE FAILED CANCELLED")
        assertThat(names(JobStage.entries)).isEqualTo("FETCHING DOWNLOADING FINISHING TRANSCRIBING")
        assertThat(names(MetaState.entries)).isEqualTo("PENDING BASIC OK FAILED")
        assertThat(names(WatchState.entries)).isEqualTo("NOT_WATCHED WATCHING WATCHED")
        assertThat(names(TranscriptSource.entries)).isEqualTo("CAPTIONS AUTO_CAPTIONS SERVICE IMPORTED")
        assertThat(names(CleanupRule.entries)).isEqualTo("OFF DAYS_7")
        assertThat(names(ThemeChoice.entries)).isEqualTo("SYSTEM LIGHT DARK")
        assertThat(names(ServiceId.entries)).isEqualTo("NONE GROQ")
    }

    @Test
    fun `TC-CON-1 clock, dispatchers and network`() {
        val fakeClock = FakeClock(time = 1_000)
        fakeClock.advanceBy(500)
        val clock: Clock = fakeClock
        val network = FakeNetwork(NetworkState.METERED)
        val monitor: NetworkMonitor = network
        network.state.value = NetworkState.OFFLINE
        val main = StandardTestDispatcher()
        val dispatchers = AppDispatchers(main, io = main, default = main)

        assertThat(clock.now()).isEqualTo(1_500)
        assertThat(monitor.state.value).isEqualTo(NetworkState.OFFLINE)
        assertThat(setOf(dispatchers.main, dispatchers.io, dispatchers.default)).containsExactly(main)
    }

    @Test
    fun `TC-CON-1 unfinished parts are hidden`() {
        assertThat(listOf(Ready.DOWNLOADS, Ready.WATCH_AND_SHARE, Ready.TEXT, Ready.STORAGE))
            .containsExactly(false, false, false, false)
    }

    @Test
    fun `TC-LNK-1 parsed link type`() {
        val link = app.cliptiffin.link.ParsedLink(
            Platform.YOUTUBE, "yt:dQw4w9WgXcQ", "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ", needsResolve = false,
        )
        assertThat(link.copy(needsResolve = true).needsResolve).isTrue()
    }

    @Test
    fun `TC-FILE-1 storage types`() {
        val usage = app.cliptiffin.files.StorageUsage(1, 2, 3)
        val file = app.cliptiffin.files.StoredFile(1, 2, 3, false, 4, WatchState.WATCHED, 5, false)
        assertThat(listOf(usage.freeBytes, file.sizeBytes)).containsExactly(3L, 3L).inOrder()
    }

    private fun describe(outcome: Outcome<Int>): String = when (outcome) {
        is Outcome.Ok -> outcome.value.toString()
        is Outcome.Err -> with(outcome.error) { "$code $detail $retryAtMs $bytesNeeded" }
    }

    @Test
    fun `TC-CON-1 a library row and its slots`() {
        val slot = Slot(JobType.VIDEO, SlotStatus.STORED, jobId = 3, error = null, sizeBytes = 9)
        val row = ClipRow(
            id = 1, platform = Platform.YOUTUBE, title = "Title", author = null, durationMs = 60_000, thumbPath = null,
            thumbWidth = null, thumbHeight = null, averageColor = null, metaState = MetaState.OK, savedAt = 5,
            watchState = WatchState.WATCHING, positionMs = 7, slots = listOf(slot),
        )

        assertThat(row.slots.single()).isEqualTo(slot)
        assertThat(SlotStatus.entries.map { it.name }).containsExactly("EMPTY", "QUEUED", "WORKING", "STORED", "FAILED").inOrder()
    }

    private fun names(entries: EnumEntries<*>): String = entries.joinToString(" ") { it.name }
}
