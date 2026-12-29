package app.cliptiffin.share

import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.core.net.toUri
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.core.Platform
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class ShareOutTest {
    private val whatsApp = ShareTarget("com.whatsapp", "WhatsApp")

    private suspend fun Rig.view(id: Long) = clips.clip(id).first()!!
    private suspend fun Rig.send(id: Long, kind: ShareKind, target: ShareTarget? = null) = (shareOut.intent(view(id), kind, target) as Outcome.Ok).value
    private fun Intent.stream() = IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
    private fun Intent.inside() = IntentCompat.getParcelableExtra(this, Intent.EXTRA_INTENT, Intent::class.java)!!

    /** A file in the app's own folder, as phase 6 stores it with the gallery switched off. */
    private suspend fun Rig.privateFile(clipId: Long, kind: MediaKind = MediaKind.VIDEO): File {
        val file = File(context.filesDir, "media/$clipId.mp4").apply { parentFile!!.mkdirs(); writeText("x") }
        val uri = Uri.fromFile(file).toString()
        privateFiles.files[uri] = 1
        db.media().insert(MediaFileEntity(clipId = clipId, kind = kind, uri = uri, inGallery = false, mime = "video/mp4", sizeBytes = 1, lastUsedAt = 0, createdAt = 0))
        return file
    }

    @Test
    fun `the link is the title and the tidied address, never the shared one`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val shared = "https://www.facebook.com/share/r/abc/?mibextid=who&fbclid=me"
        val id = rig.db.clips().insert(
            ClipEntity(
                mediaKey = "fbshare:abc", platform = Platform.FACEBOOK, canonicalUrl = "https://www.facebook.com/share/r/abc/", originalUrl = shared,
                needsResolve = true, title = "A title", savedAt = 1,
            ),
        )
        val sent = rig.send(id, ShareKind.LINK, whatsApp)
        assertThat(sent.action).isEqualTo(Intent.ACTION_SEND)
        assertThat(sent.type).isEqualTo("text/plain")
        assertThat(sent.`package`).isEqualTo("com.whatsapp")
        assertThat(sent.getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("A title\nhttps://www.facebook.com/share/r/abc/")
        assertThat(sent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isEqualTo(0)

        // A title is one line, so that the address stays alone on the last one.
        val wild = rig.clip(3, title = " One\r\ntwo\u2028three\n")
        assertThat(rig.send(wild, ShareKind.LINK, whatsApp).getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("One two three\nhttps://www.youtube.com/watch?v=aaaaaaaaaa3")

        val untitled = rig.clip(2, title = null)
        assertThat(rig.send(untitled, ShareKind.LINK, whatsApp).getStringExtra(Intent.EXTRA_TEXT)).isEqualTo("https://www.youtube.com/watch?v=aaaaaaaaaa2")
    }

    @Test
    fun `TC-SHR-1 a gallery file goes by its own address, to be read and nothing more`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val id = rig.clip(1)
        rig.file(id)
        rig.file(id, MediaKind.AUDIO)
        val video = rig.send(id, ShareKind.VIDEO, whatsApp)
        assertThat(video.stream()).isEqualTo("content://fake/$id-VIDEO".toUri())
        assertThat(video.type).isEqualTo("video/mp4")
        assertThat(video.clipData!!.itemCount).isEqualTo(1)
        assertThat(video.clipData!!.getItemAt(0).uri).isEqualTo(video.stream())
        assertThat(video.clipData!!.description.label).isNull()
        assertThat(video.flags).isEqualTo(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertThat(video.extras!!.keySet()).containsExactly(Intent.EXTRA_STREAM)
        assertThat(rig.send(id, ShareKind.AUDIO, whatsApp).type).isEqualTo("audio/mp4")
    }

    @Test
    fun `TC-SHR-1 a private file goes through the FileProvider, which knows two folders`() = rigTest { rig ->
        rig.installTaker("com.whatsapp")
        val id = rig.clip(1)
        val file = rig.privateFile(id)
        val sent = rig.send(id, ShareKind.VIDEO, whatsApp)
        assertThat(sent.stream().toString()).isEqualTo("content://${rig.context.packageName}.files/media/${file.name}")
        assertThat(sent.flags).isEqualTo(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val authority = ShareOut.authority(rig.context)
        FileProvider.getUriForFile(rig.context, authority, File(rig.context.cacheDir, "export/a.txt"))
        val others = listOf(
            rig.context.getDatabasePath("cliptiffin.db"), File(rig.context.filesDir, "settings.preferences_pb"), File(rig.context.filesDir, "media/../secret"),
            File(rig.context.cacheDir, "work/1/media.mp4"), File(rig.context.noBackupFilesDir, "x"),
        )
        for (other in others) assertThrows(other.path, IllegalArgumentException::class.java) { FileProvider.getUriForFile(rig.context, authority, other) }

        val provider = rig.context.packageManager.resolveContentProvider(authority, PackageManager.GET_META_DATA)!!
        assertThat(provider.exported).isFalse()
        assertThat(provider.grantUriPermissions).isTrue()
    }

    @Test
    fun `sharing counts as used, for the clean-up`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        rig.clock.advanceBy(7_000_000)
        rig.send(id, ShareKind.VIDEO)
        assertThat(rig.db.media().allOfClip(id).single().lastUsedAt).isEqualTo(rig.clock.now())
    }

    @Test
    fun `a file that is gone or was never there is an error, and nothing is sent`() = rigTest { rig ->
        val id = rig.clip(1)
        assertThat(rig.shareOut.intent(rig.view(id), ShareKind.VIDEO, null)).isInstanceOf(Outcome.Err::class.java)
        rig.file(id)
        rig.gallery.files.clear()
        assertThat(rig.shareOut.intent(rig.view(id), ShareKind.VIDEO, null)).isInstanceOf(Outcome.Err::class.java)
        assertThat(rig.shareOut.intent(rig.view(id), ShareKind.TEXT, null)).isInstanceOf(Outcome.Err::class.java)
    }

    @Test
    fun `TC-SHR-2 WhatsApp removed meanwhile, or More - the phone's menu with the same thing in it`() = rigTest { rig ->
        val id = rig.clip(1)
        rig.file(id)
        for (target in listOf(whatsApp, null)) {
            val menu = rig.send(id, ShareKind.VIDEO, target)
            assertThat(menu.action).isEqualTo(Intent.ACTION_CHOOSER)
            assertThat(menu.inside().stream()).isEqualTo("content://fake/$id-VIDEO".toUri())
            assertThat(menu.inside().`package`).isNull()
            // Not to ourselves: a shared link would only be saved again.
            assertThat(IntentCompat.getParcelableArrayExtra(menu, Intent.EXTRA_EXCLUDE_COMPONENTS, ComponentName::class.java)!!.toList())
                .containsExactly(ComponentName(rig.context, ShareReceiverActivity::class.java))
            // Android looks at the outer one when it gives the permission to the menu.
            assertThat(menu.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION).isNotEqualTo(0)
            assertThat(menu.clipData!!.getItemAt(0).uri).isEqualTo(menu.inside().stream())
        }
    }

    @Test
    fun `only installed apps get a button, and Business keeps the name Android knows`() = rigTest { rig ->
        assertThat(rig.shareOut.targets(ShareKind.LINK)).isEmpty()
        for (name in listOf("com.whatsapp", "com.whatsapp.w4b", "com.facebook.katana")) rig.installTaker(name)
        shadowOf(rig.context.packageManager).getInternalMutablePackageInfo("com.whatsapp.w4b").applicationInfo!!.nonLocalizedLabel = "WA Business"
        assertThat(rig.shareOut.targets(ShareKind.VIDEO).map { it.label }).containsExactly("WhatsApp", "WA Business", "Facebook").inOrder()
        assertThat(rig.shareOut.targets(ShareKind.TEXT).map { it.packageName }).containsExactly("com.whatsapp", "com.whatsapp.w4b").inOrder()
        // Not installed: no picture, no crash.
        assertThat(rig.shareOut.icon(ShareTarget("not.there", "x"), 56)).isNull()
        assertThat(ComponentName(rig.context, ShareReceiverActivity::class.java).className).isEqualTo("app.cliptiffin.share.ShareReceiverActivity")
    }
}
