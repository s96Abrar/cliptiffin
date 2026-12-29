package app.cliptiffin.ui.settings

import android.net.Uri
import app.cliptiffin.R
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.fixture
import app.cliptiffin.testing.rigTest
import app.cliptiffin.ui.components.Words
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsViewModelTest {
    private fun Rig.model() = SettingsViewModel(transfer, context.contentResolver, messages, clock, dispatchers, appScope)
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
}
