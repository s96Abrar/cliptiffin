package app.cliptiffin.ui.library

import android.content.Intent
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.JobType
import app.cliptiffin.core.NetworkMonitor
import app.cliptiffin.core.NetworkState
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.core.failures
import app.cliptiffin.data.ClipRepository
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.DeletedClips
import app.cliptiffin.data.DetailsScheduler
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibrarySort
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.files.Cleanup
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.components.playable
import app.cliptiffin.ui.storage.CleanupSwitch
import app.cliptiffin.watch.FinishedPrompt
import app.cliptiffin.watch.WatchEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface LibraryUiState {
    data object Loading : LibraryUiState
    data class Ready(
        val filter: LibraryFilter, val counts: Map<LibraryTab, Int>, val continueRow: List<ClipRow>, val rows: List<ClipRow>,
        val empty: LibraryEmpty?, val finishCard: ClipRow?, val selected: Set<Long>, val refreshing: Boolean,
        /** The card "Tidy up after watching?". Never together with [finishCard]. */
        val offerCleanup: Boolean = false,
    ) : LibraryUiState
}

/** NO_MATCH: a filter is set. */
enum class LibraryEmpty { FIRST_USE, ALL_WATCHED, NO_WATCHING, NO_WATCHED, NO_MATCH }

/** What the owner has to confirm before clips with files go. [bytes] is what that frees. */
data class DeleteQuestion(val clipIds: List<Long>, val bytes: Long, val anyProtected: Boolean)

class LibraryViewModel(
    private val clips: ClipRepository,
    private val jobs: JobRepository,
    private val finished: FinishedPrompt,
    private val deleted: DeletedClips,
    private val messages: Messages,
    private val network: NetworkMonitor,
    private val details: DetailsScheduler,
    /** The app's own scope: what the owner asked for is done also when the screen is gone. */
    private val appScope: CoroutineScope,
    private val saved: SavedStateHandle,
    media: MediaRepository,
    private val settings: SettingsRepository,
    cleanup: Cleanup,
) : ViewModel() {

    private val filter = MutableStateFlow(readFilter(saved[FILTER]))
    private val selected = MutableStateFlow(saved.get<LongArray>(SELECTED)?.toSet().orEmpty())
    private val refreshing = MutableStateFlow(false)

    private val asking = MutableStateFlow<DeleteQuestion?>(null)
    val question: StateFlow<DeleteQuestion?> = asking.asStateFlow()

    /** For the button of the filter sheet: how many clips the choice would show. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun amount(choice: LibraryFilter): Flow<Int> = clips.library(choice).map { it.size }

    /** The rows together with the filter they belong to, so a list never stands under the wrong pill. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val rows: Flow<Pair<LibraryFilter, List<ClipRow>>> = filter.flatMapLatest { wanted -> clips.library(wanted).map { wanted to it } }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val finishCard: Flow<ClipRow?> = finished.clipToAsk.flatMapLatest { id ->
        if (id == null) flowOf(null) else clips.clip(id).map { it?.row }
    }

    /** `dlg_auto_*`, when "Turn on" finds files that were watched long ago. */
    val automatic = CleanupSwitch(cleanup, appScope)

    /** Once, from the moment a clip with a file is Watched. Whoever found the switch in Storage before is never asked. */
    @OptIn(ExperimentalCoroutinesApi::class)
    private val offer: Flow<Boolean> = settings.settings.map { !it.cleanupOffered && it.cleanupRule == CleanupRule.OFF }.distinctUntilChanged()
        .flatMapLatest { may -> if (may) media.files().map { files -> files.any { it.watchState == WatchState.WATCHED && !it.isProtected } } else flowOf(false) }
        .onStart { emit(false) }
        .distinctUntilChanged()

    val state: StateFlow<LibraryUiState> = combine(
        rows,
        combine(clips.counts(), clips.continueRow(), ::Pair),
        combine(finishCard, offer, ::Pair),
        selected,
        refreshing,
    ) { (filter, rows), (counts, started), (card, offer), selected, refreshing ->
        val here = if (selected.isEmpty()) selected else rows.mapNotNullTo(LinkedHashSet()) { row -> row.id.takeIf { it in selected } }
        LibraryUiState.Ready(
            filter = filter,
            counts = counts,
            continueRow = if (filter.tab == LibraryTab.NOT_WATCHED) started else emptyList(),
            rows = rows,
            empty = if (rows.isEmpty()) emptiness(filter, counts) else null,
            finishCard = card,
            selected = here,
            refreshing = refreshing,
            offerCleanup = offer && card == null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState.Loading)

    val offline: StateFlow<Boolean> = network.state.map { it == NetworkState.OFFLINE }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    // What is shown

    fun show(tab: LibraryTab) = show(filter.value.copy(tab = tab))

    fun show(wanted: LibraryFilter) {
        if (wanted.tab != filter.value.tab) select(emptySet())
        filter.value = wanted
        saved[FILTER] = writeFilter(wanted)
    }

    /** Keeps the tab. */
    fun clearFilters() = show(LibraryFilter(tab = filter.value.tab))

    /** Pulled down. The spinner stays long enough to be seen; new titles appear by themselves when they come. */
    fun refresh() {
        if (refreshing.value) return
        if (network.state.value == NetworkState.OFFLINE) {
            messages.show(Words.text(R.string.lib_refreshed_failed))
            return
        }
        refreshing.value = true
        viewModelScope.launch(appScope.failures) {
            try {
                clips.retryDetails(atOnce = true)
                details.schedule()
                delay(REFRESH_SHOWN_MS)
            } finally {
                refreshing.value = false
            }
        }
    }

    // One clip

    /** What to start for watching this clip on its site, or null when nothing can open the link. */
    suspend fun openOutside(clipId: Long): Intent? = finished.open(clipId)

    /** For "Copy link" and the menu. */
    suspend fun clip(clipId: Long): ClipView? = clips.clip(clipId).first()

    fun answerFinished(clipId: Long, watched: Boolean) {
        appScope.launch {
            finished.forget(listOf(clipId))
            if (watched) mark(listOf(clipId), WatchState.WATCHED, WatchEvent.FINISHED)
        }
    }

    /** "Turn on" or "No thanks". Either way it isn't offered again. */
    fun answerOffer(yes: Boolean) {
        appScope.launch { settings.update { it.copy(cleanupOffered = true) } }
        if (yes) automatic.turnOn()
    }

    // Several clips

    fun toggle(clipId: Long) = select(if (clipId in selected.value) selected.value - clipId else selected.value + clipId)

    fun selectAll() = select((state.value as? LibraryUiState.Ready)?.rows?.map { it.id }?.toSet().orEmpty())

    fun stopSelecting() = select(emptySet())

    private fun select(ids: Set<Long>) {
        selected.value = ids
        saved[SELECTED] = ids.toLongArray()
    }

    fun setWatched(ids: Collection<Long>, state: WatchState = WatchState.WATCHED) {
        stopSelecting()
        val event = when (state) {
            WatchState.NOT_WATCHED -> WatchEvent.SET_NOT_WATCHED
            WatchState.WATCHING -> WatchEvent.SET_WATCHING
            WatchState.WATCHED -> WatchEvent.SET_WATCHED
        }
        appScope.launch {
            finished.forget(ids)
            mark(ids.toList(), state, event)
        }
    }

    private suspend fun mark(ids: List<Long>, state: WatchState, event: WatchEvent) {
        val before = clips.watch(ids, event)
        val words = when {
            ids.size > 1 -> Words.counted(R.plurals.snack_n_watched, before.size)
            state == WatchState.WATCHED -> Words.text(R.string.snack_marked_watched)
            state == WatchState.WATCHING -> Words.text(R.string.snack_marked_watching)
            else -> Words.text(R.string.snack_marked_not_watched)
        }
        messages.showUndo(words) { clips.restoreWatch(before) }
    }

    /** Clips without files go at once. With files the owner is asked first (rule 13). */
    fun delete(ids: Collection<Long>) {
        appScope.launch {
            // Rows know whether there are files, so a hundred links without any are not looked up one by one.
            val rows = (state.value as? LibraryUiState.Ready)?.rows.orEmpty().associateBy { it.id }
            val found = ids.filter { rows[it]?.playable ?: true }.mapNotNull { clips.clip(it).first() }
            val files = found.flatMap { listOfNotNull(it.video, it.audio) }
            if (files.isEmpty()) deleteNow(ids.toList()) else asking.value = DeleteQuestion(ids.toList(), files.sumOf { it.sizeBytes }, files.any { it.isProtected })
        }
    }

    fun answerDelete(yes: Boolean) {
        val asked = asking.value ?: return
        asking.value = null
        if (yes) appScope.launch { deleteNow(asked.clipIds) }
    }

    private suspend fun deleteNow(ids: List<Long>) {
        stopSelecting()
        finished.forget(ids)
        deleteWithUndo(ids, clips, deleted, messages)
    }

    /** "5 videos added to downloads. 2 are already on this phone". [onSee] opens Downloads. */
    fun get(type: JobType, ids: Collection<Long>, onSee: () -> Unit) {
        stopSelecting()
        appScope.launch {
            val wanted = ids.distinct()
            val here = wanted.count { id -> clips.clip(id).first()?.let { if (type == JobType.VIDEO) it.video != null else it.audio != null } ?: false }
            val added = jobs.enqueueAll(wanted, type)
            if (added == 0 && here > 0) return@launch messages.show(Words.text(R.string.snack_nothing_to_get))
            val first = Words.counted(if (type == JobType.VIDEO) R.plurals.snack_videos_added else R.plurals.snack_audio_added, added)
            val words = if (here > 0) listOf(first, Words.counted(R.plurals.snack_already_here, here)) else listOf(first)
            messages.show(words, R.string.action_see_downloads) { onSee() }
        }
    }

    private companion object {
        const val FILTER = "filter"
        const val SELECTED = "selected"
        const val REFRESH_SHOWN_MS = 800L
    }
}

/** Shared by the library and the clip's own page. */
internal suspend fun deleteWithUndo(ids: List<Long>, clips: ClipRepository, deleted: DeletedClips, messages: Messages) {
    clips.delete(ids)
    // The clean-up is asked for before the message is there: whoever sees the message can count on it.
    deleted.removeAfter(messages.undoMs)
    messages.showUndo(Words.counted(R.plurals.snack_n_deleted, ids.size)) { clips.undoDelete(ids) }
}

/** True when the owner narrowed the list. Sorting hides nothing. */
val LibraryFilter.narrows: Boolean get() = platform != null || stored.isNotEmpty() || nothingStored || underThreeMinutes

private fun emptiness(filter: LibraryFilter, counts: Map<LibraryTab, Int>): LibraryEmpty = when {
    filter.narrows -> LibraryEmpty.NO_MATCH
    filter.tab == LibraryTab.WATCHING -> LibraryEmpty.NO_WATCHING
    filter.tab == LibraryTab.WATCHED -> LibraryEmpty.NO_WATCHED
    (counts[LibraryTab.ALL] ?: 0) > 0 -> LibraryEmpty.ALL_WATCHED
    else -> LibraryEmpty.FIRST_USE
}

// A filter as one short text, so it fits into the state Android keeps. Unknown words from another version are ignored.
internal fun writeFilter(filter: LibraryFilter): String = buildList {
    add(filter.tab.name)
    add(filter.sort.name)
    filter.platform?.let { add(it.name) }
    filter.stored.forEach { add(it.name) }
    if (filter.nothingStored) add(NOTHING)
    if (filter.underThreeMinutes) add(SHORT)
}.joinToString(" ")

internal fun readFilter(text: String?): LibraryFilter {
    val words = text?.split(" ")?.toSet() ?: return LibraryFilter()
    return LibraryFilter(
        tab = LibraryTab.entries.firstOrNull { it.name in words } ?: LibraryTab.NOT_WATCHED,
        platform = Platform.entries.firstOrNull { it.name in words },
        stored = JobType.entries.filterTo(mutableSetOf()) { it.name in words },
        nothingStored = NOTHING in words,
        underThreeMinutes = SHORT in words,
        sort = LibrarySort.entries.firstOrNull { it.name in words } ?: LibrarySort.NEWEST,
    )
}

private const val NOTHING = "NOTHING_STORED"
private const val SHORT = "UNDER_3_MIN"
