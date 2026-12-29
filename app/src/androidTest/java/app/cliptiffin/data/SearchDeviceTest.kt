package app.cliptiffin.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.core.Platform
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.RecordingScheduler
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SearchDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private suspend fun titled(db: ClipTiffinDatabase, repo: ClipRepository, key: String, title: String): Long {
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = "yt:$key", platform = Platform.YOUTUBE, canonicalUrl = "https://www.youtube.com/watch?v=$key",
                originalUrl = "https://youtu.be/$key", needsResolve = false, savedAt = 1,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
        repo.rename(id, title)
        return id
    }

    /** The first three rows of TC-SRCH-2, in a file database, on the device's own SQLite. */
    @Test
    fun TC_SRCH_2_scripts() = runTest {
        val db = ClipTiffinDatabase.open(context, "device-search.db")
        try {
            val repo = ClipRepository(db, RecordingScheduler(), FakeClock(time = 1))
            val search = SearchRepository(db)
            val kho = titled(db, repo, "a", "কি খবর")
            titled(db, repo, "b", "কা কু কে")
            assertThat(search.search("কি").map { it.row.id }).containsExactly(kho)

            val music = titled(db, repo, "c", "বাংলা গান")
            titled(db, repo, "d", "ব ল")
            assertThat(search.search("বাং").map { it.row.id }).containsExactly(music)
            assertThat(search.search("বাংলা").map { it.row.id }).containsExactly(music)

            val arabic = titled(db, repo, "e", "مُحَمَّد يقرأ")
            assertThat(search.search("محمد").map { it.row.id }).containsExactly(arabic)
            assertThat(search.search("مُحَمَّد").map { it.row.id }).containsExactly(arabic)
        } finally {
            db.close()
        }
    }
}
