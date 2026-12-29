package app.cliptiffin.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.cliptiffin.R
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.Clock
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.ImportSummary
import app.cliptiffin.data.LibraryTransfer
import app.cliptiffin.data.MediaRepository
import app.cliptiffin.data.Settings
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.engine.EngineUpdater
import app.cliptiffin.engine.VideoEngine
import app.cliptiffin.files.AppWiper
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.files.WipeResult
import app.cliptiffin.files.Written
import app.cliptiffin.files.writeDocument
import app.cliptiffin.jobs.QueueScheduler
import app.cliptiffin.transcript.ServiceKeyStore
import app.cliptiffin.ui.components.Messages
import app.cliptiffin.ui.components.Words
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryFileUiState(val reading: Boolean = false, val badFile: Boolean = false)

/** What the last tap on "Check now" gave. It stays until the screen is opened again. */
enum class EngineCheck { CHECKING, LATEST, UPDATED, FAILED }

/**
 * The row for the engine. [version] is null while it is asked for, which takes some seconds the first time, and when
 * [cannotStart]. [checkedAt] is null when nobody ever got an answer.
 */
data class EngineUiState(val version: String? = null, val checkedAt: Long? = null, val check: EngineCheck? = null, val cannotStart: Boolean = false)

/** S-09. [groqOn]: consent was given and there is a code that works on this phone. */
data class SettingsUiState(val settings: Settings, val engine: EngineUiState, val groqOn: Boolean, val usage: StorageUsage)

/** "Delete everything". After [WORKING] Android ends the app, unless files remain. */
sealed interface WipeUiState {
    data object None : WipeUiState
    data object Working : WipeUiState
    data class FilesRemain(val count: Int) : WipeUiState
}

/** [settings] writes in the app's scope: each choice applies at once and is kept when the screen closes a moment later. */
class SettingsViewModel(
    private val transfer: LibraryTransfer,
    private val files: ContentResolver,
    private val messages: Messages,
    private val clock: Clock,
    private val dispatchers: AppDispatchers,
    /** The app's own scope: leaving Settings doesn't stop a file half-way. */
    private val appScope: CoroutineScope,
    private val settings: SettingsRepository,
    media: MediaRepository,
    private val engine: VideoEngine,
    private val updater: EngineUpdater,
    private val keys: ServiceKeyStore,
    private val queue: QueueScheduler,
    private val wiper: AppWiper,
) : ViewModel() {
    private val shown = MutableStateFlow(LibraryFileUiState())
    val libraryFile: StateFlow<LibraryFileUiState> = shown.asStateFlow()

    // What this screen found out about the engine. The updater knows the version only after a check.
    private val askedVersion = MutableStateFlow<Outcome<String>?>(null)
    private val check = MutableStateFlow<EngineCheck?>(null)

    private val engineRow: Flow<EngineUiState> = combine(updater.status, askedVersion, check) { status, asked, check ->
        val version = status.version ?: (asked as? Outcome.Ok)?.value
        // A check that runs by itself is shown too: "Check now" would only wait for it.
        EngineUiState(version, status.lastCheckedAt, if (status.updating) EngineCheck.CHECKING else check, cannotStart = version == null && asked is Outcome.Err)
    }

    /** Null until the settings are read. */
    val state: StateFlow<SettingsUiState?> = combine(settings.settings, engineRow, keys.hasKey, media.usage()) { saved, engine, hasKey, usage ->
        SettingsUiState(saved, engine, groqOn = hasKey && saved.consentedService == ServiceId.GROQ, usage)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val wiping = MutableStateFlow<WipeUiState>(WipeUiState.None)
    val wipe: StateFlow<WipeUiState> = wiping.asStateFlow()

    // Choices

    fun setQuality(platform: Platform, quality: VideoQuality) = change {
        if (platform == Platform.YOUTUBE) it.copy(qualityYouTube = quality) else it.copy(qualityFacebook = quality)
    }

    /** What waits for Wi-Fi may start now, and what runs over mobile data stops by itself. */
    fun setWifiOnly(on: Boolean) {
        appScope.launch {
            settings.update { it.copy(wifiOnly = on) }
            queue.schedule()
        }
    }

    fun setShowInGallery(on: Boolean) = change { it.copy(showInGallery = on) }

    /** Null: "Same as the video". */
    fun setLanguage(code: String?) = change { it.copy(transcriptLanguage = code) }

    fun setTheme(theme: ThemeChoice) = change { it.copy(theme = theme) }

    fun setEngineAutoUpdate(on: Boolean) = change { it.copy(engineAutoUpdate = on) }

    /** After `dlg_groq_off_*`. The consent goes first, and the code goes also when the phone is too full to write that down. */
    fun turnOffGroq() {
        appScope.launch {
            try {
                settings.update { it.copy(consentedService = ServiceId.NONE, serviceSetupStarted = false) }
            } finally {
                keys.clear()
            }
        }
    }

    private fun change(how: (Settings) -> Settings) {
        appScope.launch { settings.update(how) }
    }

    // The engine

    /** Call it when the screen opens, never at the start of the app: the first call unpacks Python. */
    fun askVersion() {
        // "You have the latest version" was true yesterday.
        check.update { if (it == EngineCheck.CHECKING) it else null }
        if (updater.status.value.version != null || askedVersion.value is Outcome.Ok) return
        appScope.launch { askedVersion.value = engine.version() }
    }

    /** "Check now". Waits for a running download, which can take long. */
    fun checkNow() {
        if (check.value == EngineCheck.CHECKING) return
        check.value = EngineCheck.CHECKING
        appScope.launch {
            var found: EngineCheck? = null
            try {
                found = when (updater.update(force = true)) {
                    is EngineUpdateResult.Updated -> EngineCheck.UPDATED
                    EngineUpdateResult.UpToDate -> EngineCheck.LATEST
                    is EngineUpdateResult.Failed -> EngineCheck.FAILED
                }
            } finally {
                check.value = found
            }
        }
    }

    // The library file

    /** Always the same shape, whatever calendar and digits the phone uses. */
    fun suggestedName(): String = "cliptiffin-library-${Instant.ofEpochMilli(clock.now()).atZone(ZoneId.systemDefault()).toLocalDate()}.json"

    fun export(to: Uri) {
        appScope.launch {
            val written = withContext(dispatchers.io) { files.writeDocument(to) { transfer.export(it) } }
            messages.show(
                when (written) {
                    is Written.Complete -> Words.counted(R.plurals.snack_exported, written.value)
                    Written.NotAtAll -> Words.text(R.string.snack_export_failed)
                    Written.Partly -> Words.text(R.string.snack_export_partly)
                },
            )
        }
    }

    fun import(from: Uri) {
        if (shown.value.reading) return
        shown.value = LibraryFileUiState(reading = true)
        appScope.launch {
            val answer = carefully { files.openInputStream(from)?.use { transfer.import(it) } }
            shown.value = LibraryFileUiState(badFile = answer !is Outcome.Ok)
            if (answer is Outcome.Ok) messages.show(*sentences(answer.value).toTypedArray())
        }
    }

    fun closeBadFile() = shown.update { it.copy(badFile = false) }

    /** Null when the other app's file couldn't be opened or read. Its message is never shown or logged. */
    private suspend fun <T> carefully(work: suspend () -> T?): T? = withContext(dispatchers.io) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun sentences(done: ImportSummary): List<Words> = buildList {
        if (done.added > 0) add(Words.counted(R.plurals.snack_imported, done.added))
        if (done.updated > 0) add(Words.counted(R.plurals.snack_import_updated, done.updated))
        if (isEmpty()) add(Words.text(R.string.import_nothing_new))
        if (done.skipped > 0) add(Words.counted(R.plurals.snack_import_skipped, done.skipped))
    }

    // Delete everything

    /** After the word was typed, and again from `dlg_wipe_rest_*`: "Try again" is false, "Delete the rest" is true. */
    fun deleteEverything(evenIfFilesRemain: Boolean) {
        if (wiping.value == WipeUiState.Working) return
        wiping.value = WipeUiState.Working
        appScope.launch {
            var next: WipeUiState = WipeUiState.None
            try {
                when (val result = wiper.deleteEverything(evenIfFilesRemain)) {
                    is WipeResult.FilesRemain -> next = WipeUiState.FilesRemain(result.uris.size)
                    WipeResult.Closing -> next = WipeUiState.Working    // the app ends any moment now
                    WipeResult.Refused -> messages.show(Words.text(R.string.snack_wipe_refused))
                }
            } finally {
                wiping.value = next
            }
        }
    }

    /** The owner closed `dlg_wipe_rest_*` with the back key: what is left stays, and the library lists it. */
    fun closeWipe() {
        if (wiping.value is WipeUiState.FilesRemain) wiping.value = WipeUiState.None
    }
}
