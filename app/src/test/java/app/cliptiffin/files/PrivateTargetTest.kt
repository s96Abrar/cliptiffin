package app.cliptiffin.files

import android.content.Context
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.AppDispatchers
import app.cliptiffin.core.MediaKind
import com.google.common.truth.Truth.assertThat
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrivateTargetTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dispatchers = AppDispatchers(Dispatchers.Unconfined, Dispatchers.Unconfined, Dispatchers.Unconfined)
    private val target = PrivateTarget(context, dispatchers)

    @Test
    fun `TC-FILE-2 private files`() = runTest {
        val first = target.createPending(MediaKind.VIDEO, "a.mp4", "video/mp4")
        val second = target.createPending(MediaKind.VIDEO, "a.mp4", "video/mp4")
        assertThat(first).isNotEqualTo(second)
        assertThat(target.pendingUris()).hasSize(2)

        File(first.toUri().path!!).writeBytes(ByteArray(7))
        assertThat(target.finish(first)).isEqualTo(7L)
        assertThat(target.pendingUris()).containsExactly(second)
        assertThat(target.exists(first)).isTrue()

        assertThat(target.delete(first)).isTrue()
        assertThat(target.delete(first)).isTrue()
        assertThat(target.exists(first)).isFalse()
    }

    @Test
    fun `TC-FILE-2 private target stays in its folders`() = runTest {
        val files = context.filesDir
        val keep = File(files, "keep.txt").apply { writeText("keep") }
        val cacheExport = File(context.cacheDir, "export/12").apply { mkdirs(); File(this, "data").writeText("x") }
        val attacks = listOf(
            "thumbs/../keep.txt", "file://${keep.path}", "file://${files.path}/media/../keep.txt",
            "export/..", "thumbs/", "keep.txt",
        )
        for (attack in attacks) {
            assertThat(target.delete(attack)).isTrue()
        }
        assertThat(keep.exists()).isTrue()

        assertThat(target.delete("export/12")).isTrue()
        assertThat(cacheExport.exists()).isFalse()
    }
}
