package app.cliptiffin.files

import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GalleryTargetTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dispatchers = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val target = GalleryTarget(context, dispatchers)

    @Test
    fun TC_FILE_2_gallery_names() = runTest {
        for (name in listOf("\uD83D\uDE00".repeat(80), "\u0995".repeat(300))) {
            val fileName = FileNames.forMedia(name, "abc", "mp4")
            val uri = target.createPending(MediaKind.VIDEO, fileName, "video/mp4")
            target.write(uri) { fd -> Os.write(fd, ByteArray(3), 0, 3) }
            assertThat(target.finish(uri)).isEqualTo(3L)
            assertThat(target.exists(uri)).isTrue()
            assertThat(target.delete(uri)).isTrue()
        }
    }

    @Test
    fun TC_DEL_4_file_already_gone() = runTest {
        val uri = target.createPending(MediaKind.VIDEO, "gone.mp4", "video/mp4")
        assertThat(target.pendingUris()).contains(uri)
        target.write(uri) { fd -> Os.write(fd, ByteArray(3), 0, 3) }
        target.finish(uri)
        assertThat(target.pendingUris()).doesNotContain(uri)
        context.contentResolver.delete(android.net.Uri.parse(uri), null, null)
        assertThat(target.exists(uri)).isFalse()
        assertThat(target.delete(uri)).isTrue()
    }

    /** Nothing was written, so there is no file: it must never appear in the gallery as an empty video. */
    @Test
    fun TC_FILE_2_nothing_written() = runTest {
        val uri = target.createPending(MediaKind.VIDEO, "empty.mp4", "video/mp4")
        val error = runCatching { target.finish(uri) }.exceptionOrNull()
        assertThat(error).isInstanceOf(java.io.FileNotFoundException::class.java)
        assertThat(target.delete(uri)).isTrue()
        assertThat(target.exists(uri)).isFalse()
        assertThat(target.pendingUris()).doesNotContain(uri)
    }
}
