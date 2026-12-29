package app.cliptiffin.share

import android.content.Intent
import androidx.core.net.toUri
import app.cliptiffin.core.MediaKind
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the phone's player is given. That it really can only read that one file is checked on a phone. */
@RunWith(RobolectricTestRunner::class)
class OpenFileTest {
    private suspend fun Rig.open(clipId: Long, kind: MediaKind = MediaKind.VIDEO) =
        openFile.intent(db.media().allOfClip(clipId).single { it.kind == kind })

    private fun Intent.isOnlyTheFile(address: String, type: String) {
        assertThat(action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(data).isEqualTo(address.toUri())
        assertThat(this.type).isEqualTo(type)
        assertThat(flags).isEqualTo(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertThat(flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION).isEqualTo(0)
        assertThat(extras).isNull()                                     // no title and no link
        assertThat(clipData).isNull()
        assertThat(`package`).isNull()                                  // no app is named
        assertThat(component).isNull()
    }

    @Test
    fun `TC-PLY-1 a gallery file by its own address and exact type, to be read and nothing more`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        rig.file(id, MediaKind.AUDIO)
        rig.open(id)!!.isOnlyTheFile("content://fake/$id-VIDEO", "video/mp4")
        // The type is the file's own, whatever that is.
        assertThat(rig.open(id, MediaKind.AUDIO)!!.data).isEqualTo("content://fake/$id-AUDIO".toUri())
    }

    @Test
    fun `TC-PLY-1 a private file goes through the FileProvider`() = rigTest { rig ->
        val id = rig.clip(1)
        val file = rig.privateFile(id, MediaKind.AUDIO)
        rig.open(id, MediaKind.AUDIO)!!.isOnlyTheFile("content://${rig.context.packageName}.files/media/${file.name}", "audio/mp4")
    }

    @Test
    fun `TC-PLY-3 a file that is gone gives nothing to start`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        rig.gallery.files.clear()
        assertThat(rig.open(id)).isNull()
    }
}
