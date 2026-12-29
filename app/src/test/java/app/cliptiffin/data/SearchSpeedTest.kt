package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.Platform
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.RecordingScheduler
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.seconds

/** TC-PERF-3: prints the times; asserts only the numbers of results. Times never block a merge. */
@RunWith(RobolectricTestRunner::class)
class SearchSpeedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000_000)

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "speed.db")
    }

    @After
    fun close() {
        db.close()
    }

    @Test
    fun `TC-PERF-3 search in 1,000 clips`() = runTest(timeout = 300.seconds) {
        val repo = ClipRepository(db, RecordingScheduler(), clock)
        val search = SearchRepository(db)
        for (n in 1..1_000) {
            val id = db.clips().insert(
                ClipEntity(
                    mediaKey = "yt:c$n", platform = Platform.YOUTUBE, canonicalUrl = "https://www.youtube.com/watch?v=c$n",
                    originalUrl = "https://youtu.be/c$n", needsResolve = false, savedAt = n.toLong(),
                ),
            )
            db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
            repo.rename(id, if (n == 500) "common rare" else "common clip $n")
        }

        val common = TimeSource.Monotonic.markNow()
        val commonHits = search.search("common")
        println("TC-PERF-3 common word in 1,000 clips: ${common.elapsedNow().inWholeMilliseconds} ms, ${commonHits.size} hits")
        assertThat(commonHits).hasSize(100)

        val rare = TimeSource.Monotonic.markNow()
        val rareHits = search.search("rare")
        println("TC-PERF-3 rare word: ${rare.elapsedNow().inWholeMilliseconds} ms, ${rareHits.size} hits")
        assertThat(rareHits).hasSize(1)

        val list = TimeSource.Monotonic.markNow()
        val rows = repo.library(LibraryFilter(tab = LibraryTab.ALL)).first()
        println("TC-PERF-3 library list: ${list.elapsedNow().inWholeMilliseconds} ms, ${rows.size} rows")
        assertThat(rows).hasSize(1_000)
    }
}
