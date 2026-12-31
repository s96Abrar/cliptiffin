package app.cliptiffin.ui.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.data.FoundIn
import app.cliptiffin.data.SearchHit
import app.cliptiffin.data.SearchRepository
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.data.oneLine
import app.cliptiffin.ui.nav.Route
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** S-08. [hits] is null before the first search; [hitsFor] is what they were found with, which may be older than [query]. */
data class SearchUiState(
    val query: String, val recent: List<String> = emptyList(), val searching: Boolean = false, val hits: List<SearchHit>? = null, val hitsFor: String = "",
)

class SearchViewModel(
    private val search: SearchRepository,
    private val settings: SettingsRepository,
    private val saved: SavedStateHandle,
    private val appScope: CoroutineScope,
    /** Waits until the owner stops typing. A test lets the time pass itself. */
    private val pause: suspend () -> Unit = { delay(PAUSE_MS) },
) : ViewModel() {
    private data class Results(val searching: Boolean = false, val hits: List<SearchHit>? = null, val hitsFor: String = "")

    private val query = MutableStateFlow(saved.get<String>(QUERY).orEmpty())
    private val round = MutableStateFlow(0)
    private val results = MutableStateFlow(Results())

    val state: StateFlow<SearchUiState> = combine(query, results, settings.settings.map { it.recentSearches }.distinctUntilChanged()) { query, found, recent ->
        // The words change first and the results a moment later. Old results never stand beside an emptied box.
        if (tooShort(query.trim())) SearchUiState(query, recent) else SearchUiState(query, recent, found.searching, found.hits, found.hitsFor)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState(query.value))

    init {
        viewModelScope.launch {
            var lastRound = 0
            combine(query, round) { query, round -> query.trim() to round }.distinctUntilChanged().collectLatest { (words, round) ->
                if (tooShort(words)) {
                    results.value = Results()
                    return@collectLatest
                }
                results.update { it.copy(searching = true) }
                // Not after coming back: the owner isn't typing then.
                if (round == lastRound) pause()
                lastRound = round
                results.value = Results(hits = search.search(words), hitsFor = words)
            }
        }
    }

    fun type(text: String) {
        val short = text.take(MOST_QUERY)
        saved[QUERY] = short
        query.value = short
    }

    /** The screen can be seen again: a clip may have been deleted, or lost its text. */
    fun refresh() = round.update { it + 1 }

    private fun tooShort(words: String) = words.codePointCount(0, words.length) < FEWEST

    /** Where a tapped result leads: to the line, or to the clip. Only now is the search worth remembering. */
    fun open(hit: SearchHit): Route {
        val words = oneLine(state.value.hitsFor)
        if (words.isNotEmpty()) appScope.launch { settings.update { now -> now.copy(recentSearches = (listOf(words) + now.recentSearches.filterNot { it.equals(words, ignoreCase = true) }).take(KEPT)) } }
        return if (hit.foundIn == FoundIn.TEXT) Route.Transcript(hit.row.id, line = hit.segmentIndex) else Route.Clip(hit.row.id)
    }

    fun clearRecent() {
        appScope.launch { settings.update { it.copy(recentSearches = emptyList()) } }
    }

    companion object {
        const val PAUSE_MS = 200L
        private const val FEWEST = 2
        private const val KEPT = 5
        private const val MOST_QUERY = 200
        private const val QUERY = "query"
    }
}
