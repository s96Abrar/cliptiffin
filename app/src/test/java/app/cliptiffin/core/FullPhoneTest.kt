package app.cliptiffin.core

import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.R
import app.cliptiffin.share.ShareKind
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import app.cliptiffin.ui.components.Words
import app.cliptiffin.ui.downloads.askForNotifications
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import kotlinx.coroutines.flow.first
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * What the owner does on a phone without any room never ends the app: an error nobody catches would fail these tests. The rest of
 * it is in PhoneFullTest, StorageViewModelTest, SettingsViewModelTest, RemovingTest and CleanupTest.
 */
@RunWith(RobolectricTestRunner::class)
class FullPhoneTest {
    private val said = Words.text(R.string.snack_not_stored)

    @Test
    fun `TC-SET-7 a clip still opens, and only the question afterwards is missing`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        rig.settingsFull = true
        assertThat(rig.finished.open(id)).isNotNull()
        rig.finished.notOpened(id)
        assertThat(rig.finished.clipToAsk.first()).isNull()
    }

    @Test
    fun `TC-SET-7 a clip opens when its row can't be changed`() = rigTest { rig ->
        rig.install("com.google.android.youtube")
        val id = rig.clip(1)
        rig.fillPhone("UPDATE ON clip")
        assertThat(rig.finished.open(id)).isNotNull()
        rig.finished.notOpened(id)
    }

    @Test
    fun `TC-SET-7 a stored file is still shared`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val id = rig.clip(1)
        rig.file(id)
        val page = rig.sharePage(id, ShareKind.VIDEO)
        page.state.first { it?.missing == false }
        rig.fillPhone("UPDATE ON media_file")
        var sent = false
        page.send(null, { true }) { sent = true }
        until { sent }
    }

    @Test
    fun `TC-SET-7 pulling the library down says so`() = rigTest { rig ->
        rig.clip(1, title = null)
        rig.db.openHelper.writableDatabase.execSQL("UPDATE clip SET meta_state = 'FAILED', meta_error = 'OFFLINE'")
        val library = rig.library()
        rig.fillPhone("UPDATE ON clip")
        library.refresh()
        assertThat(rig.messages.current.first { it != null }!!.words).containsExactly(said)
    }

    @Test
    fun `TC-SET-7 Android's question about notifications waits for the next start`() = rigTest { rig ->
        var asked = 0
        rig.settingsFull = true
        askForNotifications(rig.settings, granted = false) { asked++ }
        assertThat(asked).isEqualTo(0)
        rig.settingsFull = false
        askForNotifications(rig.settings, granted = false) { asked++ }
        assertThat(asked).isEqualTo(1)
    }

    /** Without a listener WorkManager itself ends the app, a second after every start. */
    @Test
    fun `TC-SET-7 WorkManager that can't write doesn't end the app`() {
        ClipTiffinApp().workManagerConfiguration.initializationExceptionHandler!!.accept(IOException("No space left on device"))
    }
}
