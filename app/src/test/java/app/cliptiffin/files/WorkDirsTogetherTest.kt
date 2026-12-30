package app.cliptiffin.files

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors

class WorkDirsTogetherTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** A job that is being stopped and "Delete everything" may both clear up the same folder. */
    @Test
    fun `two that clear the same folder at once don't get in each other's way`() {
        val dirs = WorkDirs(temp.root)
        val together = CyclicBarrier(2)
        val pool = Executors.newFixedThreadPool(2)
        try {
            repeat(3_000) {
                File(dirs.dirFor(1), "part").writeText("x")
                List(2) { pool.submit(Callable { together.await(); dirs.clear(1) }) }.forEach { it.get() }
                assertThat(dirs.jobIds()).isEmpty()
            }
        } finally {
            pool.shutdownNow()
        }
    }
}
