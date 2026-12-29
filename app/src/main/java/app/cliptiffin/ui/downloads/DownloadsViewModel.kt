package app.cliptiffin.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.Clock
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.engine.EngineUpdater
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.slowJobs
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.components.Words
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [canTryAgain] is false while the site asked for a pause. [isSlow] adds `clip_slow`. */
data class DownloadRow(
    val item: DownloadItem, val waitingFor: WaitingFor?, val isSlow: Boolean, val canTryAgain: Boolean,
    /** The stored file this job made, if it is still there. */
    val sizeBytes: Long? = null,
)

/** [groups] has only groups with rows, in the order of the screen. Null until the first list is there. */
data class DownloadsUiState(val groups: List<Pair<DownloadGroup, List<DownloadRow>>>?, val hintClosed: Boolean = true)

/** S-06. [media] only for the sizes of finished files. The percent isn't in [state]: only the bar of the running row reads [progress] (TRD section 7.7). */
class DownloadsViewModel(
    private val jobs: JobRepository,
    media: MediaRepository,
    val progress: StateFlow<Map<Long, EngineProgress>>,
    /** What "Copy details" copies. A failed job without an entry has none. */
    val details: StateFlow<Map<Long, String>>,
    private val updater: EngineUpdater,
    private val settings: SettingsRepository,
    network: NetworkMonitor,
    private val messages: Messages,
    private val clock: Clock,
    /** The app's own scope: what the owner asked for is done also when the screen is gone. */
    private val appScope: CoroutineScope,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {

    private val checkRuns = MutableStateFlow(false)
    /** "Check now" is off meanwhile. It waits for a running download, which can take long. */
    val checking: StateFlow<Boolean> = checkRuns.asStateFlow()

    /** The day ends, and so do the pauses of the sites. Runs only while the screen is open. */
    private val minutes = flow {
        while (true) {
            emit(clock.now())
            delay(MINUTE_MS)
        }
    }

    private val sizes = media.files().map { files -> files.associate { (it.clipId to it.kind) to it.sizeBytes } }

    private val listed = jobs.observe().combine(sizes) { items, stored -> items to stored }

    val state: StateFlow<DownloadsUiState> = combine(listed, network.state, settings.settings, progress.slowJobs(), minutes) { (items, stored), net, saved, slow, _ ->
        val now = clock.now()
        val groups = items.groupBy { downloadGroup(it, now, zone()) }
        val shown = DownloadGroup.entries.mapNotNull { group ->
            val rows = groups[group]?.map {
                DownloadRow(it, waitingFor(it, net, saved.wifiOnly), it.jobId in slow, canTryAgain = (it.error?.retryAtMs ?: 0) <= now, sizeBytes = kindOf(it.type)?.let { kind -> stored[it.clipId to kind] })
            }
            // The newest first where it is about the past.
            rows?.let { group to if (group == DownloadGroup.DONE_TODAY) it.sortedByDescending { row -> row.item.updatedAt } else it }
        }
        DownloadsUiState(shown, saved.notificationHintClosed)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DownloadsUiState(null))

    fun cancel(jobId: Long) {
        appScope.launch {
            jobs.cancel(jobId)
            messages.showUndo(Words.text(R.string.snack_cancelled)) { jobs.retry(jobId) }
        }
    }

    /** Without Undo: that would start the download again, also when the site asked for a pause. */
    fun dismiss(jobId: Long) {
        appScope.launch { jobs.dismiss(jobId) }
    }

    fun useMobileData(jobId: Long) {
        appScope.launch { jobs.useMobileData(jobId) }
    }

    fun tryAgain(jobId: Long) {
        appScope.launch { jobs.retry(jobId) }
    }

    /** A new engine puts the waiting jobs back into the queue by itself. */
    fun checkNow() {
        if (!checkRuns.compareAndSet(expect = false, update = true)) return
        appScope.launch {
            try {
                when (val result = updater.update(force = true)) {
                    is EngineUpdateResult.Updated -> messages.show(Words.text(R.string.set_engine_updated, result.version))
                    EngineUpdateResult.UpToDate -> messages.show(Words.text(R.string.set_engine_latest))
                    is EngineUpdateResult.Failed -> messages.show(Words.text(R.string.err_outdated_check_failed))
                }
            } finally {
                checkRuns.value = false
            }
        }
    }

    fun closeHint() {
        appScope.launch { settings.update { it.copy(notificationHintClosed = true) } }
    }

    private fun kindOf(type: JobType): MediaKind? = when (type) {
        JobType.VIDEO -> MediaKind.VIDEO
        JobType.AUDIO -> MediaKind.AUDIO
        JobType.TRANSCRIPT -> null
    }

    private companion object {
        const val MINUTE_MS = 60_000L
    }
}
