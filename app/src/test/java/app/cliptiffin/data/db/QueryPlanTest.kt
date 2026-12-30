package app.cliptiffin.data.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.core.WatchState
import com.google.common.truth.Truth.assertWithMessage
import java.util.Collections
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Runs every query that grows with the library and asks SQLite how it finds the rows. */
@RunWith(RobolectricTestRunner::class)
class QueryPlanTest {
    private val seen: MutableSet<String> = Collections.synchronizedSet(linkedSetOf())
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), ClipTiffinDatabase::class.java)
        .setQueryCallback({ sql, _ -> seen += sql }, Runnable::run)
        .build()

    @After fun close() = db.close()

    @Test fun `no query reads a whole table`() = runTest {
        db.library().items(WatchState.entries, null, false, false, false, false, false, false, "NEWEST").first()
        db.library().continueRow().first()
        db.library().counts().first()
        db.library().clip(1).first()
        db.library().itemsById(listOf(1, 2))
        db.clips().byKey("yt:a")
        db.clips().waitingForDetails()
        db.clips().retryAllDetails(listOf(ErrorCode.NO_LINK), 1, 1)
        db.clips().hide(listOf(1, 2), 1)
        db.trash().addFilesOfPurgedClips(1, 1)
        db.clips().purgeSearchRows(1)
        db.clips().purge(1)
        db.media().hiddenBefore(1, 1)
        db.media().uriOfHidden(1)
        db.media().touchOfClips(listOf(1, 2), 1)
        db.media().storedFilesNow()
        db.jobs().ofType(1, JobType.VIDEO)
        db.jobs().cancelOfClips(listOf(1, 2), 1)
        db.jobs().requeueOutdated(1)
        db.jobs().nextDue(1, unmetered = true, wifiOnly = true)
        db.transcripts().ofClip(1).first()
        db.search().matches("\"a*\"")
        db.search().firstHits("\"a*\"", listOf(1, 2))
        db.search().lineAt(1, 1)
        db.search().lines(1, 0, 2)

        val queries = seen.toList().filter { sql ->
            Regex("^\\s*(SELECT|INSERT|UPDATE|DELETE)").containsMatchIn(sql) && "room_table" !in sql && "sqlite_master" !in sql && "changes()" !in sql
        }
        assertWithMessage("queries seen").that(queries.size).isAtLeast(24)
        for (sql in queries) {
            val plan = db.openHelper.writableDatabase.query("EXPLAIN QUERY PLAN $sql").use { rows ->
                buildList { while (rows.moveToNext()) add(rows.getString(3)) }
            }
            // The search table is always "scanned"; INDEX 1 and above mean by rowid or by word, 0 means all of it.
            val slow = plan.filter { it.startsWith("SCAN") && !Regex("VIRTUAL TABLE INDEX [1-9]").containsMatchIn(it) }
            assertWithMessage(sql).that(slow).isEmpty()
        }
    }
}
