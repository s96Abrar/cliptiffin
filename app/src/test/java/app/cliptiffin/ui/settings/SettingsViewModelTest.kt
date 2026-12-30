package app.cliptiffin.ui.settings

import android.net.Uri
import app.cliptiffin.R
import app.cliptiffin.core.AppError
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.core.ServiceId
import app.cliptiffin.core.ThemeChoice
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.engine.EngineStatus
import app.cliptiffin.engine.EngineUpdateResult
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.fixture
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    private fun Rig.model() = settingsPage()
    private suspend fun Rig.saved() = settings.settings.first()
    private fun Rig.file(name: String) = File(context.cacheDir, name)

    private suspend fun Rig.said(): List<Words> {
        val message = messages.current.first { it != null }!!
        messages.gone(message)
        return message.words
    }

    @Test
    fun `TC-LEX-1 export and import with the numbers said`() = rigTest { rig ->
        val model = rig.model()
        val file = rig.file("in.json").apply { writeText(fixture("library-import.json")) }
        model.import(Uri.fromFile(file))
        assertThat(rig.said()).containsExactly(Words.counted(R.plurals.snack_imported, 4), Words.counted(R.plurals.snack_import_skipped, 2)).inOrder()
        assertThat(model.libraryFile.value).isEqualTo(LibraryFileUiState())
        model.import(Uri.fromFile(file))
        assertThat(rig.said()).containsExactly(Words.text(R.string.import_nothing_new), Words.counted(R.plurals.snack_import_skipped, 2)).inOrder()

        // A longer file with the same name is overwritten to its end.
        val out = rig.file("out.json").apply { writeText("x".repeat(100_000)) }
        model.export(Uri.fromFile(out))
        assertThat(rig.said()).containsExactly(Words.counted(R.plurals.snack_exported, 4))
        assertThat(out.readText()).endsWith("]}")
    }

    @Test
    fun `TC-LEX-2 a bad file and a file that is gone`() = rigTest { rig ->
        val model = rig.model()
        model.import(Uri.fromFile(rig.file("bad.json").apply { writeText("nothing") }))
        assertThat(model.libraryFile.first { it.badFile }.reading).isFalse()
        model.closeBadFile()
        assertThat(model.libraryFile.value.badFile).isFalse()
        model.import(Uri.fromFile(rig.file("missing.json")))
        model.libraryFile.first { it.badFile }
        model.export(Uri.fromFile(File(rig.context.cacheDir, "no/such/folder.json")))
        assertThat(rig.said()).containsExactly(Words.text(R.string.snack_export_failed))
    }

    @Test
    fun `the suggested name`() = rigTest { rig ->
        assertThat(rig.model().suggestedName()).isEqualTo("cliptiffin-library-2026-01-01.json")
    }

    @Test
    fun `TC-SET-1 each choice is kept and takes effect`() = rigTest { rig ->
        val model = rig.model()
        model.setQuality(Platform.YOUTUBE, VideoQuality.P480)
        model.setQuality(Platform.FACEBOOK, VideoQuality.DATA_SAVER)
        model.setShowInGallery(false)
        model.setLanguage("bn")
        model.setTheme(ThemeChoice.DARK)
        model.setEngineAutoUpdate(false)
        until { !rig.saved().engineAutoUpdate }
        assertThat(rig.queue.calls.get()).isEqualTo(0)
        model.setWifiOnly(false)
        until { rig.queue.calls.get() == 1 }                            // what waited for Wi-Fi may start
        // Read back as a new process would: from the file, not from the screen.
        val saved = rig.saved()
        assertThat(saved.qualityYouTube to saved.qualityFacebook).isEqualTo(VideoQuality.P480 to VideoQuality.DATA_SAVER)
        assertThat(listOf(saved.showInGallery, saved.wifiOnly, saved.engineAutoUpdate)).containsExactly(false, false, false)
        assertThat(saved.transcriptLanguage to saved.theme).isEqualTo("bn" to ThemeChoice.DARK)
        assertThat(model.state.first { it != null }!!.settings).isEqualTo(saved)
        model.setLanguage(null)
        until { rig.saved().transcriptLanguage == null }
    }

    @Test
    fun `TC-SET-3 the figure is the size of the files`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id, bytes = 700)
        rig.file(id, MediaKind.AUDIO, bytes = 30)
        val usage = rig.model().state.first { it != null }!!.usage
        assertThat(usage.videoBytes to usage.audioBytes).isEqualTo(700L to 30L)
    }

    @Test
    fun `TC-SET-5 the version is asked for by the screen, and only once`() = rigTest { rig ->
        rig.updater.status.value = EngineStatus(null, null, lastCheckOk = true, updating = false)
        var asked = 0
        rig.engine.onVersion = { asked++; Outcome.Ok("2026.12.12") }
        val model = rig.model()
        assertThat(model.state.first { it != null }!!.engine).isEqualTo(EngineUiState())
        assertThat(asked).isEqualTo(0)
        model.askVersion()
        assertThat(model.state.first { it?.engine?.version != null }!!.engine).isEqualTo(EngineUiState("2026.12.12"))
        model.askVersion()
        assertThat(asked).isEqualTo(1)
    }

    @Test
    fun `TC-SET-5 an engine that can't start says so and is asked again`() = rigTest { rig ->
        rig.updater.status.value = EngineStatus(null, null, lastCheckOk = true, updating = false)
        rig.engine.onVersion = { Outcome.Err(AppError(ErrorCode.ENGINE_NOT_READY)) }
        val model = rig.model()
        model.askVersion()
        model.state.first { it?.engine?.cannotStart == true }
        rig.engine.onVersion = { Outcome.Ok("2026.12.12") }
        model.askVersion()
        assertThat(model.state.first { it?.engine?.version != null }!!.engine.cannotStart).isFalse()
    }

    @Test
    fun `TC-SET-5 check now, with every answer, and the version stays in sight`() = rigTest { rig ->
        val model = rig.model()
        val goOn = CompletableDeferred<Unit>()
        rig.updater.onUpdate = { goOn.await() }
        model.checkNow()
        assertThat(model.state.first { it?.engine?.check == EngineCheck.CHECKING }!!.engine.version).isEqualTo("2026.12.12")
        model.checkNow()                                                // a second tap does nothing
        goOn.complete(Unit)
        model.state.first { it?.engine?.check == EngineCheck.LATEST }
        assertThat(rig.updater.calls).containsExactly("update(true)")

        rig.updater.onUpdate = {}
        rig.updater.result = EngineUpdateResult.Failed(AppError(ErrorCode.OFFLINE))
        model.checkNow()
        assertThat(model.state.first { it?.engine?.check == EngineCheck.FAILED }!!.engine.version).isEqualTo("2026.12.12")

        rig.updater.onUpdate = { rig.updater.status.value = rig.updater.status.value.copy(version = "2027.01.01") }
        rig.updater.result = EngineUpdateResult.Updated("2027.01.01")
        model.checkNow()
        assertThat(model.state.first { it?.engine?.check == EngineCheck.UPDATED }!!.engine.version).isEqualTo("2027.01.01")

        model.askVersion()                                              // opened again: the answer is an old one
        assertThat(model.state.first { it?.engine?.check == null }!!.engine).isEqualTo(EngineUiState("2027.01.01", checkedAt = 1))
    }

    @Test
    fun `turning Groq off takes the consent and the code`() = rigTest { rig ->
        rig.keys.write("gsk_testTESTtest")
        rig.settings.update { it.copy(consentedService = ServiceId.GROQ) }
        val model = rig.model()
        assertThat(model.state.first { it != null }!!.groqOn).isTrue()
        model.turnOffGroq()
        model.state.first { it?.groqOn == false }
        until { rig.cipher.lost }
        assertThat(rig.saved().consentedService).isEqualTo(ServiceId.NONE)
        assertThat(rig.keys.read()).isNull()
    }

    @Test
    fun `a full phone ends nothing, and the code goes all the same`() = rigTest { rig ->
        rig.keys.write("gsk_testTESTtest")
        rig.settings.update { it.copy(consentedService = ServiceId.GROQ) }
        rig.settingsFull = true
        val model = rig.model()
        model.turnOffGroq()
        model.state.first { it?.groqOn == false }
        assertThat(rig.cipher.lost).isTrue()
        assertThat(rig.said()).containsExactly(Words.text(R.string.snack_not_stored))
        model.setTheme(ThemeChoice.DARK)
        assertThat(rig.said()).containsExactly(Words.text(R.string.snack_not_stored))
        assertThat(rig.saved().theme).isEqualTo(ThemeChoice.SYSTEM)
    }

    @Test
    fun `TC-SET-4 delete everything, files that stay, and the rest`() = rigTest { rig ->
        val id = rig.clip(1)
        val stuck = rig.db.media().uriOf(rig.file(id))!!
        rig.file(id, MediaKind.AUDIO)
        rig.gallery.stuck += stuck
        val model = rig.model()
        model.deleteEverything(evenIfFilesRemain = false)
        assertThat(model.wipe.first { it is WipeUiState.FilesRemain }).isEqualTo(WipeUiState.FilesRemain(1))
        assertThat(rig.wiped).isEmpty()
        model.closeWipe()
        assertThat(model.wipe.value).isEqualTo(WipeUiState.None)
        model.deleteEverything(evenIfFilesRemain = true)
        until { rig.wiped.isNotEmpty() }
        until { rig.wiped.size == 2 }
        assertThat(rig.wiped).containsExactly("plans", "clear").inOrder()
        assertThat(model.wipe.value).isEqualTo(WipeUiState.Working)     // no button comes back while the app closes
    }
}
