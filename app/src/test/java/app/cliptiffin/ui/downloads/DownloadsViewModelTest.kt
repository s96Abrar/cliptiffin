package app.cliptiffin.ui.downloads

import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.R
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.fakes.FakeVideoEngine.Companion.failed
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.jobs.slowJobs
import app.cliptiffin.testing.QueueRig
import app.cliptiffin.testing.queueTest
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.downloads.DownloadGroup.DONE_TODAY
import app.cliptiffin.ui.downloads.DownloadGroup.NEEDS_YOU
import app.cliptiffin.ui.downloads.DownloadGroup.NEXT
import app.cliptiffin.ui.downloads.DownloadGroup.NOW
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DownloadsViewModelTest {
    private val dhaka = ZoneId.of("Asia/Dhaka")

    @After
    fun reset() = Dispatchers.resetMain()

    private fun item(state: JobState, code: ErrorCode? = null, at: Long = 0, waits: Boolean = false) = DownloadItem(
        1, 1, "", null, Platform.YOUTUBE, JobType.VIDEO, state, null, null, waits, code?.let { AppError(it) }, at,
    )

    @Test
    fun `TC-JOB-22 every row of the table`() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val noon = 1_767_247_200_000                                    // 2026-01-01 12:00 in Dhaka
        val hour = 3_600_000L
        fun group(item: DownloadItem) = downloadGroup(item, noon, dhaka)
        assertThat(group(item(JobState.RUNNING))).isEqualTo(NOW)
        assertThat(group(item(JobState.QUEUED))).isEqualTo(NEXT)
        for (code in ErrorCode.entries) assertWithMessage("$code").that(group(item(JobState.FAILED, code))).isEqualTo(if (code == ErrorCode.EXTRACTOR_OUTDATED) NEXT else NEEDS_YOU)
        assertThat(group(item(JobState.DONE, at = noon - 12 * hour))).isEqualTo(DONE_TODAY)
        assertThat(group(item(JobState.DONE, at = noon - 12 * hour - 1))).isNull()
        assertThat(group(item(JobState.CANCELLED, at = noon))).isNull()
    }

    @Test
    fun `what a job waits for`() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val video = item(JobState.QUEUED, waits = true)
        assertThat(waitingFor(video, NetworkState.OFFLINE, true)).isEqualTo(WaitingFor.INTERNET)
        assertThat(waitingFor(video, NetworkState.METERED, true)).isEqualTo(WaitingFor.WIFI)
        assertThat(waitingFor(video, NetworkState.METERED, false)).isEqualTo(WaitingFor.TURN)
        assertThat(waitingFor(item(JobState.QUEUED), NetworkState.METERED, true)).isEqualTo(WaitingFor.TURN)
        assertThat(waitingFor(video, NetworkState.UNMETERED, true)).isEqualTo(WaitingFor.TURN)
        assertThat(ErrorCode.entries.filter { waitsForUpdate(item(JobState.FAILED, it)) }).containsExactly(ErrorCode.EXTRACTOR_OUTDATED)
        assertThat(waitingFor(item(JobState.RUNNING), NetworkState.OFFLINE, true)).isNull()
    }

    @Test
    fun `slow after twenty seconds without news, not while the file is saved`() = runTest {
        Dispatchers.setMain(Dispatchers.Unconfined)
        val progress = MutableStateFlow(mapOf(1L to EngineProgress(5, JobStage.DOWNLOADING)))
        val seen = mutableListOf<Set<Long>>()
        backgroundScope.launch { progress.slowJobs().collect { seen += it } }
        delay(19_000)
        progress.value = mapOf(1L to EngineProgress(6, JobStage.DOWNLOADING))
        delay(19_000)
        assertThat(seen).containsExactly(emptySet<Long>())
        delay(2_000)
        assertThat(seen.last()).containsExactly(1L)
        progress.value = mapOf(1L to EngineProgress(100, JobStage.FINISHING))
        delay(60_000)
        assertThat(seen.last()).isEmpty()
    }

    private val pages = mutableListOf<DownloadsViewModel>()

    /** Ends the pages before Main goes away: the database may still be answering them. */
    private fun pageTest(test: suspend TestScope.(QueueRig) -> Unit) = queueTest { rig ->
        try {
            test(rig)
        } finally {
            withContext(NonCancellable) { pages.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
        }
    }

    private fun QueueRig.page(test: TestScope): Pair<DownloadsViewModel, Messages> {
        Dispatchers.setMain(dispatchers.main)
        clock.isStopped = true
        val messages = Messages(clock, scope) { it }
        return DownloadsViewModel(jobs, media, runner.progress, runner.details, updater, settings, network, messages, clock, scope, { dhaka }).also { page ->
            pages += page
            test.backgroundScope.launch(dispatchers.main) { page.state.collect {} }
        } to messages
    }

    private suspend fun DownloadsViewModel.until(check: (Map<DownloadGroup, List<DownloadRow>>) -> Boolean) =
        state.first { it.groups != null && check(it.groups.orEmpty().toMap()) }.groups!!.toMap()

    @Test
    fun `groups in the order of the screen, empty ones left out`() = pageTest { rig ->
        val bad = rig.job(rig.clip(1))
        val done = rig.job(rig.clip(2))
        val running = rig.job(rig.clip(3))
        val next = rig.job(rig.clip(4))
        val there = CompletableDeferred<Unit>()
        rig.engine.onDownload = { request, _ ->
            when (request.jobId) {
                bad -> Outcome.Err(AppError(ErrorCode.RATE_LIMITED))
                running -> { there.complete(Unit); awaitCancellation() }
                else -> rig.fetched(request)
            }
        }
        val (page, _) = rig.page(this)
        backgroundScope.launch(rig.dispatchers.io) { rig.runner.runEligible() }
        there.await()

        // The sizes come from a list of their own, which may be a moment behind the jobs.
        val groups = page.until { it.size == 4 && it[DONE_TODAY]!!.single().sizeBytes != null }
        assertThat(groups.keys).containsExactly(NOW, NEXT, NEEDS_YOU, DONE_TODAY).inOrder()
        assertThat(groups.values.map { rows -> rows.single().item.jobId }).containsExactly(running, next, bad, done).inOrder()
        assertThat(groups[NEEDS_YOU]!!.single().canTryAgain).isFalse()
        assertThat(groups[DONE_TODAY]!!.single().sizeBytes).isEqualTo(rig.db.media().allOfClip(groups[DONE_TODAY]!!.single().item.clipId).single().sizeBytes)
        rig.clock.ahead += 3_600_000                                    // and then by itself
        page.until { it[NEEDS_YOU]!!.single().canTryAgain }
    }

    @Test
    fun `TC-JOB-11 mobile data from the row`() = pageTest { rig ->
        rig.network.state.value = NetworkState.METERED
        val id = rig.job(rig.clip(1))
        val (page, _) = rig.page(this)
        page.until { it[NEXT]?.single()?.waitingFor == WaitingFor.WIFI }
        page.useMobileData(id)
        page.until { it[NEXT]?.single()?.waitingFor == WaitingFor.TURN }
    }

    @Test
    fun `cancelled, and Undo queues it again`() = pageTest { rig ->
        val id = rig.job(rig.clip(1))
        val (page, messages) = rig.page(this)
        page.until { it.isNotEmpty() }
        page.cancel(id)
        page.until { it.isEmpty() }
        val message = messages.current.first { it != null }!!
        assertThat(message.words.single().id).isEqualTo(R.string.snack_cancelled)
        messages.tapped(message)
        page.until { it.isNotEmpty() }
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.QUEUED)
    }

    @Test
    fun `check now runs once and says what came of it`() = pageTest { rig ->
        rig.job(rig.clip(1))
        rig.engine.onDownload = { _, _ -> failed(ErrorCode.EXTRACTOR_OUTDATED) }
        rig.settings.update { it.copy(engineAutoUpdate = false) }
        rig.runner.runEligible()
        val (page, messages) = rig.page(this)
        page.until { it[NEXT]?.single()?.let { row -> waitsForUpdate(row.item) } == true }

        val answer = CompletableDeferred<Unit>()
        rig.updater.onUpdate = { answer.await() }
        rig.updater.result = EngineUpdateResult.Updated("2026.12.20")
        page.checkNow()
        page.checkNow()
        assertThat(page.checking.value).isTrue()
        answer.complete(Unit)
        assertThat(messages.current.first { it != null }!!.words.single().word).isEqualTo("2026.12.20")
        page.checking.first { !it }
        assertThat(rig.updater.calls).containsExactly("update(true)")
    }
}
