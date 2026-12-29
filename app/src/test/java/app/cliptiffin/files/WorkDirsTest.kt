package app.cliptiffin.files

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WorkDirsTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `TC-FILE-2 dirFor creates and clear removes`() {
        val dirs = WorkDirs(folder.root)
        val dir = dirs.dirFor(5)
        assertThat(dir.isDirectory).isTrue()
        File(dir, "quality").writeText("x")
        dirs.clear(5)
        assertThat(dir.exists()).isFalse()
    }

    @Test
    fun `TC-FILE-2 orphans are removed only when old and not active`() {
        val old = 1_000L
        val fresh = 9_000L
        val active = folder.newFolder("1").also { it.setLastModified(old) }
        val freshOrphan = folder.newFolder("2").also { it.setLastModified(fresh) }
        val oldOrphan = folder.newFolder("3").also { it.setLastModified(old) }
        val unknown = folder.newFolder("notes").also { it.setLastModified(old) }

        WorkDirs(folder.root).clearOrphans(activeJobIds = setOf(1L), olderThan = 5_000L)

        assertThat(active.exists()).isTrue()
        assertThat(freshOrphan.exists()).isTrue()
        assertThat(oldOrphan.exists()).isFalse()
        assertThat(unknown.exists()).isFalse()
    }
}
