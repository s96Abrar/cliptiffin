package app.cliptiffin.ui.clip

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.Settings
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.TranscriptRepository
import app.cliptiffin.engine.EngineProgress
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.jobs.slowJobs
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.downloads.waitingFor
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.library.deleteWithUndo
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.WatchEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ClipUiState {
    data object Loading : ClipUiState
    data object Gone : ClipUiState
    /**
     * [jobs] and [waiting] are this clip's, by kind. [quality] is the one a video tap gets (null: ask first).
     * [autoUpdate] is the setting "Update automatically" (it changes the words of EXTRACTOR_OUTDATED).
     */
    data class Ready(
        val clip: ClipView, val askFinished: Boolean, val showSlotHint: Boolean, val offline: Boolean,
        val slow: Boolean, val finishSetup: Boolean,
        val jobs: Map<JobType, DownloadItem> = emptyMap(),
        val waiting: Map<JobType, WaitingFor> = emptyMap(),
        val quality: VideoQuality? = null,
        val autoUpdate: Boolean = true,
    ) : ClipUiState
}

class ClipViewModel(
    asked: Long,
    private val clips: ClipRepository,
    private val finished: FinishedPrompt,
    private val deleted: DeletedClips,
    private val messages: Messages,
    private val moved: MovedClips,
    network: NetworkMonitor,
    private val media: MediaRepository,
    private val jobs: JobRepository,
    private val settings: SettingsRepository,
    private val transcripts: TranscriptRepository,
    private val keys: ServiceKeyStore,
    /** Percentages and details of the running and failed jobs, read only while drawing (TRD section 7.7). */
    val progress: StateFlow<Map<Long, EngineProgress>>,
    val details: StateFlow<Map<Long, String>>,
    /** The app's own scope: what the owner asked for is done also when the screen is gone. */
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val asking = MutableStateFlow<DeleteQuestion?>(null)
    val question: StateFlow<DeleteQuestion?> = asking.asStateFlow()

    // The share link may turn out to be another clip while this screen is open.
    private val id: StateFlow<Long> = moved.follow(asked).stateIn(viewModelScope, SharingStarted.Eagerly, moved.current(asked))

    private class Conditions(val saved: Settings, val net: NetworkState, val slow: Set<Long>)

    private val conditions = combine(settings.settings, network.state, progress.slowJobs()) { saved, net, slow -> Conditions(saved, net, slow) }

    private fun clipJobs(clipId: Long): Flow<List<DownloadItem>> = jobs.observe().map { items -> items.filter { it.clipId == clipId } }

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ClipUiState> = combine(id.flatMapLatest { clips.clip(it) }, finished.clipToAsk, id.flatMapLatest(::clipJobs), conditions) { clip, toAsk, items, c ->
        if (clip == null) {
            ClipUiState.Gone
        } else {
            // One job per kind: a clip has one video job and one audio job at most.
            val byType = items.associateBy { it.type }
            ClipUiState.Ready(
                clip, toAsk == clip.row.id, showSlotHint = !c.saved.slotHintDone, offline = c.net == NetworkState.OFFLINE,
                slow = byType.values.any { it.jobId in c.slow }, finishSetup = c.saved.serviceSetupStarted && byType[JobType.TRANSCRIPT]?.error?.code == ErrorCode.SERVICE_KEY_NEEDED,
                jobs = byType,
                waiting = byType.mapNotNull { (type, item) -> waitingFor(item, c.net, c.saved.wifiOnly)?.let { type to it } }.toMap(),
                quality = when (clip.row.platform) {
                    Platform.YOUTUBE -> c.saved.qualityYouTube
                    Platform.FACEBOOK -> c.saved.qualityFacebook
                },
                autoUpdate = c.saved.engineAutoUpdate,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ClipUiState.Loading)

    suspend fun openOutside(): Intent? = finished.open(id.value)

    /**
     * A tap on an empty box. Video asks for a quality first, when there is none for this site yet (S-05).
     * The first use of a box ends the hint under it.
     */
    fun get(type: JobType, onAskQuality: () -> Unit) {
        val ready = state.value as? ClipUiState.Ready ?: return
        val clip = id.value
        appScope.launch { settings.update { it.copy(slotHintDone = true) } }
        if (type == JobType.VIDEO && ready.quality == null) {
            onAskQuality()
        } else {
            val quality = ready.quality.takeIf { type == JobType.VIDEO }
            appScope.launch { jobs.enqueue(clip, type, quality) }
        }
    }

    /**
     * A tap on a Text box that failed for want of a code. Groq may have been set up meanwhile for another clip: then this one
     * is simply asked for again. Otherwise S-12 opens; after "code not accepted" at the step where a new one is pasted.
     */
    fun getTextHelp(onHelp: () -> Unit) {
        val clip = id.value
        val rejected = (state.value as? ClipUiState.Ready)?.jobs?.get(JobType.TRANSCRIPT)?.error?.code == ErrorCode.SERVICE_KEY_REJECTED
        viewModelScope.launch {
            if (!rejected && settings.settings.first().consentedService == ServiceId.GROQ && keys.read() != null) {
                appScope.launch { jobs.enqueue(clip, JobType.TRANSCRIPT) }
            } else {
                if (rejected) settings.update { it.copy(serviceSetupStarted = true) }
                onHelp()
            }
        }
    }

    /** After the question "Remove the text?". */
    fun removeText() {
        val clip = id.value
        appScope.launch { transcripts.remove(clip) }
    }

    /** S-05's "Get video". [remember] saves the quality for this site. A video that waits or runs is cancelled first. */
    fun getVideo(quality: VideoQuality, remember: Boolean) {
        val clip = id.value
        appScope.launch {
            val platform = clips.clip(clip).first()?.row?.platform ?: return@launch
            settings.update {
                val seen = it.copy(slotHintDone = true)
                when {
                    !remember -> seen
                    platform == Platform.YOUTUBE -> seen.copy(qualityYouTube = quality)
                    else -> seen.copy(qualityFacebook = quality)
                }
            }
            // Enqueue changes nothing for a job that is still active, so that one goes first.
            val active = jobs.observe().first()
                .firstOrNull { it.clipId == clip && it.type == JobType.VIDEO && (it.state == JobState.QUEUED || it.state == JobState.RUNNING) }
            // The same quality again: what runs or waits stays, with what it has fetched and its leave to use mobile data.
            if (active?.quality == quality) return@launch
            active?.let { jobs.cancel(it.jobId) }
            jobs.enqueue(clip, JobType.VIDEO, quality)
        }
    }

    fun cancel(jobId: Long) {
        appScope.launch {
            jobs.cancel(jobId)
            messages.showUndo(Words.text(R.string.snack_cancelled)) { jobs.retry(jobId) }
        }
    }

    fun useMobileData(jobId: Long) {
        appScope.launch { jobs.useMobileData(jobId) }
    }

    fun tryAgain(jobId: Long) {
        appScope.launch { jobs.retry(jobId) }
    }

    /** Protect on or off for every stored file of this clip: video and audio, those that exist. */
    fun protect(on: Boolean) {
        val clip = id.value
        appScope.launch {
            val found = clips.clip(clip).first() ?: return@launch
            listOfNotNull(found.video, found.audio).forEach { media.setProtected(it.id, on) }
        }
    }

    /** Removes one stored file, with Undo. [size] makes the words "Removed 188 MB…". The file itself stays until Undo has passed. */
    fun removeFile(kind: MediaKind, size: (Long) -> String) {
        val clip = id.value
        appScope.launch {
            val found = clips.clip(clip).first() ?: return@launch
            val file = (if (kind == MediaKind.VIDEO) found.video else found.audio) ?: return@launch
            media.remove(listOf(file.id))
            deleted.removeAfter(messages.undoMs)
            messages.showUndo(Words.text(R.string.snack_removed, size(file.sizeBytes))) { media.undoRemove(listOf(file.id)) }
        }
    }

    fun setStatus(state: WatchState) {
        val event = when (state) {
            WatchState.NOT_WATCHED -> WatchEvent.SET_NOT_WATCHED
            WatchState.WATCHING -> WatchEvent.SET_WATCHING
            WatchState.WATCHED -> WatchEvent.SET_WATCHED
        }
        appScope.launch {
            finished.forget(listOf(id.value))
            clips.watch(listOf(id.value), event)
        }
    }

    fun answerFinished(watched: Boolean) {
        val clip = id.value
        appScope.launch {
            finished.forget(listOf(clip))
            if (!watched) return@launch
            val before = clips.watch(listOf(clip), WatchEvent.FINISHED)
            messages.showUndo(Words.text(R.string.snack_marked_watched)) { clips.restoreWatch(before) }
        }
    }

    /** "Check again" and "Try details again": this clip only, whatever went wrong before. */
    fun tryDetailsAgain() {
        appScope.launch { clips.retryDetails(id.value) }
    }

    /** Asks first when there are files (rule 13). [onGone] leaves the screen. */
    fun delete(onGone: () -> Unit) {
        viewModelScope.launch {
            val clip = clips.clip(id.value).first() ?: return@launch onGone()
            val files = listOfNotNull(clip.video, clip.audio)
            if (files.isEmpty()) deleteNow(onGone) else asking.value = DeleteQuestion(listOf(clip.row.id), files.sumOf { it.sizeBytes }, files.any { it.isProtected })
        }
    }

    fun answerDelete(yes: Boolean, onGone: () -> Unit) {
        asking.value = null
        if (yes) deleteNow(onGone)
    }

    private fun deleteNow(onGone: () -> Unit) {
        val clip = id.value
        appScope.launch {
            finished.forget(listOf(clip))
            deleteWithUndo(listOf(clip), clips, deleted, messages)
        }
        onGone()
    }
}
