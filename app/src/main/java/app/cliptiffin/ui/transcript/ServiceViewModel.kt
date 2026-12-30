package app.cliptiffin.ui.transcript

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.isNotStored
import app.cliptiffin.data.MovedClips
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.jobs.JobRepository
import app.cliptiffin.transcript.ServiceKey
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.transcript.TranscriptService
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class KeyCheck { EMPTY, WRONG_FORMAT, CHECKING, WORKS, REJECTED, NOT_REACHED }

/** S-12, steps A and B. Null while the settings are read. */
sealed interface ServiceUiState {
    data object Explain : ServiceUiState

    /** All is set up: close the sheet. */
    data object Done : ServiceUiState

    /** [ending]: the last 4 characters of the code, the only part of it that a screen ever gets. */
    data class EnterKey(val opened: Boolean, val clipboardHasText: Boolean, val check: KeyCheck, val ending: String = "") : ServiceUiState
}

/**
 * The pasted code lives in one private field until "Agree" is tapped, and in no state, saved instance, log or message.
 * It is stored, and the consent recorded, by that tap alone. After Android has closed the app it has to be pasted again.
 */
class ServiceViewModel(
    /** Null: opened from Settings. */
    private val asked: Long?,
    private val service: TranscriptService,
    private val keys: ServiceKeyStore,
    private val settings: SettingsRepository,
    private val jobs: JobRepository,
    private val moved: MovedClips,
    private val messages: Messages,
    private val saved: SavedStateHandle,
    private val appScope: CoroutineScope,
) : ViewModel() {
    private val shown = MutableStateFlow<ServiceUiState?>(null)
    val state: StateFlow<ServiceUiState?> = shown.asStateFlow()

    private var pasted: String? = null
    private var checking: Job? = null

    init {
        viewModelScope.launch {
            val now = settings.settings.first()
            val clip = asked?.let(moved::current)
            val rejected = clip != null && jobs.observe().first().any { it.clipId == clip && it.type == JobType.TRANSCRIPT && it.error?.code == ErrorCode.SERVICE_KEY_REJECTED }
            shown.value = when {
                // Set up meanwhile for another clip: this one is simply asked for again.
                clip != null && !rejected && now.consentedService == ServiceId.GROQ && keys.read() != null -> {
                    appScope.launch { jobs.enqueue(clip, JobType.TRANSCRIPT) }
                    ServiceUiState.Done
                }
                // "Check code": what is missing is a new one.
                rejected || now.serviceSetupStarted -> start()
                else -> ServiceUiState.Explain
            }
        }
    }

    private fun start() = ServiceUiState.EnterKey(opened = saved[OPENED] ?: false, clipboardHasText = false, check = KeyCheck.EMPTY)

    /** "Set up Groq". From now on the sheet opens at step B, also after a restart. */
    fun setUp() {
        appScope.launch { settings.update { it.copy(serviceSetupStarted = true) } }
        shown.value = start()
    }

    /** "Open Groq" was tapped. */
    fun opened() {
        saved[OPENED] = true
        change { it.copy(opened = true) }
    }

    /** Whether there is a text on the clipboard: Android says so without showing it. Its content is asked for by [paste] only. */
    fun clipboard(hasText: Boolean) = change { it.copy(clipboardHasText = hasText) }

    /** Checks the shape here, then asks Groq whether it works. Another paste replaces the first, also while that one is checked. */
    fun paste(text: String) {
        checking?.cancel()
        pasted = null
        val key = text.trim()
        if (!ServiceKey.looksRight(key)) {
            change { it.copy(check = KeyCheck.WRONG_FORMAT, ending = "") }
            return
        }
        change { it.copy(check = KeyCheck.CHECKING, ending = key.takeLast(ENDING)) }
        checking = viewModelScope.launch {
            val answer = service.checkKey(key)
            if (answer is Outcome.Ok) pasted = key
            change {
                it.copy(
                    check = when {
                        answer is Outcome.Ok -> KeyCheck.WORKS
                        (answer as Outcome.Err).error.code == ErrorCode.SERVICE_KEY_REJECTED -> KeyCheck.REJECTED
                        else -> KeyCheck.NOT_REACHED
                    },
                )
            }
        }
    }

    /** "Agree and get text", or "Agree and turn on". The only place that stores the key and the consent. */
    fun agree() {
        val key = pasted ?: return
        pasted = null                                                    // a second tap does nothing
        viewModelScope.launch {
            // In the app's scope: leaving right after the tap must not lose half of it.
            val stored = try {
                withContext(appScope.coroutineContext) { keepAndGo(key) }
            } catch (e: Exception) {
                if (!e.isNotStored) throw e
                pasted = key                                            // the phone is full: the same tap works later
                return@launch messages.show(Words.text(R.string.snack_not_stored))
            }
            if (stored) shown.value = ServiceUiState.Done else {
                change { it.copy(check = KeyCheck.EMPTY, ending = "") }
                messages.show(Words.text(R.string.err_unknown_title))
            }
        }
    }

    private suspend fun keepAndGo(key: String): Boolean {
        if (!keys.write(key)) return false
        settings.update { it.copy(consentedService = ServiceId.GROQ, serviceSetupStarted = false) }
        // Only the clip the sheet was opened for: that is what the button says.
        asked?.let { jobs.enqueue(moved.current(it), JobType.TRANSCRIPT) }
        return true
    }

    private fun change(how: (ServiceUiState.EnterKey) -> ServiceUiState.EnterKey) = shown.update { if (it is ServiceUiState.EnterKey) how(it) else it }

    override fun onCleared() {
        pasted = null
    }

    private companion object {
        const val OPENED = "opened"
        const val ENDING = 4
    }
}
