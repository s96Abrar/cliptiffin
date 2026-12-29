package app.cliptiffin.data

import android.database.sqlite.SQLiteFullException
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.WatchState
import app.cliptiffin.files.CleanupPolicy
import app.cliptiffin.testing.Rig
import app.cliptiffin.testing.rigTest
import app.cliptiffin.testing.until
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Removing files by hand and by the daily clean-up: nothing half, nothing twice, and nothing the owner still uses. */
@RunWith(RobolectricTestRunner::class)
class RemovingTest {
    private val day = 24 * 3_600_000L

    private suspend fun Rig.stored(n: Int, watchedDaysAgo: Int? = 30, usedDaysAgo: Int = 30, protected: Boolean = false, kind: MediaKind = MediaKind.VIDEO): Long {
        val clipId = db.clips().byKey("yt:aaaaaaaaaa$n")?.id ?: clip(n, state = if (watchedDaysAgo == null) WatchState.NOT_WATCHED else WatchState.WATCHED)
        if (watchedDaysAgo != null) {
            db.clips().setWatchState(clipId, WatchState.NOT_WATCHED, 0)
            db.clips().setWatchState(clipId, WatchState.WATCHED, clock.now() - watchedDaysAgo * day)
        }
        return file(clipId, kind, bytes = n * 1_000L, protected = protected).also { db.media().touch(it, clock.now() - usedDaysAgo * day) }
    }

    private suspend fun Rig.there(): List<Long> = media.files().first().map { it.mediaId }.sorted()

    @Test
    fun `TC-CLN-2 the button frees what it says, and link, text and status stay`() = rigTest { rig ->
        val one = rig.stored(1)
        val two = rig.stored(2, usedDaysAgo = 0)
        val kept = rig.stored(3, protected = true)
        val open = rig.stored(4, watchedDaysAgo = null)
        val removed = rig.media.remove(CleanupPolicy::removableByHand)
        assertThat(removed.mediaIds).containsExactly(one, two)
        assertThat(removed.bytes).isEqualTo(3_000)
        assertThat(rig.there()).containsExactly(kept, open)
        rig.clock.advanceBy(11_000)
        assertThat(rig.media.purgeRemoved(rig.clock.now())).isEmpty()
        assertThat(rig.gallery.files).hasSize(2)
        val clip = rig.clips.clip(rig.db.clips().byKey("yt:aaaaaaaaaa1")!!.id).first()!!
        assertThat(clip.video).isNull()
        assertThat(clip.row.watchState).isEqualTo(WatchState.WATCHED)
        assertThat(clip.row.title).isEqualTo("Clip 1")
    }

    @Test
    fun `TC-CLN-3 a file that can't be deleted comes back and the rest go on`() = rigTest { rig ->
        val ids = (1..3).map { rig.stored(it) }
        val stuck = rig.db.media().uriOf(ids[1])!!
        rig.gallery.stuck += stuck
        rig.media.remove(ids)
        rig.clock.advanceBy(11_000)
        assertThat(rig.media.purgeRemoved(rig.clock.now())).containsExactly(ids[1])
        assertThat(rig.there()).containsExactly(ids[1])
        assertThat(rig.gallery.files.keys).containsExactly(stuck)
        // Nothing remembers it as removed: it is an ordinary file again.
        assertThat(rig.media.purgeRemoved(rig.clock.now() + day)).isEmpty()
        assertThat(rig.there()).containsExactly(ids[1])
    }

    @Test
    fun `TC-CLN-3 a gallery that throws counts as a file that can't be deleted`() = rigTest { rig ->
        val ids = (1..2).map { rig.stored(it) }
        rig.gallery.failing += rig.db.media().uriOf(ids[0])!!
        rig.media.remove(ids)
        rig.clock.advanceBy(11_000)
        assertThat(rig.media.purgeRemoved(rig.clock.now())).containsExactly(ids[0])
        assertThat(rig.there()).containsExactly(ids[0])
    }

    @Test
    fun `TC-CLN-3 a file deleted elsewhere just leaves`() = rigTest { rig ->
        val id = rig.stored(1)
        rig.gallery.files.clear()
        rig.media.remove(listOf(id))
        rig.clock.advanceBy(11_000)
        assertThat(rig.media.purgeRemoved(rig.clock.now())).isEmpty()
        assertThat(rig.db.media().uriOf(id)).isNull()
    }

    @Test
    fun `TC-CLN-3 the owner is told, and Try again tries again`() = rigTest { rig ->
        val id = rig.stored(1)
        val uri = rig.db.media().uriOf(id)!!
        rig.gallery.stuck += uri
        rig.media.remove(listOf(id))
        rig.clock.advanceBy(11_000)
        rig.deleted.removeAfter(10_000)
        rig.later.advanceUntilIdle()
        until { rig.toldNotRemoved.get() == 1 }
        assertThat(rig.deleted.notRemoved.value).containsExactly(id)
        rig.deleted.tryAgain()
        until { rig.toldNotRemoved.get() == 2 }
        rig.gallery.stuck.clear()
        rig.deleted.tryAgain()
        until { rig.db.media().uriOf(id) == null }
        assertThat(rig.deleted.notRemoved.value).isEmpty()
        assertThat(rig.gallery.files).isEmpty()
    }

    @Test
    fun `TC-CLN-4 cut off at any file, the next run finishes and nothing is half removed`() = rigTest { rig ->
        for (killedAt in 1..3) {
            val ids = (1..3).map { rig.stored(it) }
            var seen = 0
            rig.gallery.beforeDelete = { if (++seen == killedAt) throw CancellationException("stopped") }
            val run = launch { rig.media.removeForGood { CleanupPolicy.removable(it, CleanupRule.DAYS_7, 0, rig.clock.now()) } }
            run.join()
            assertThat(run.isCancelled).isTrue()
            rig.gallery.beforeDelete = {}
            // No row that is shown is without its file, and no file is without a row.
            assertThat(rig.there()).isEmpty()
            assertThat(rig.gallery.files.keys).containsExactlyElementsIn(ids.mapNotNull { rig.db.media().uriOf(it) })
            assertThat(rig.media.purgeRemoved(rig.clock.now())).isEmpty()
            assertThat(rig.gallery.files).isEmpty()
            assertThat(ids.mapNotNull { rig.db.media().uriOf(it) }).isEmpty()
        }
    }

    @Test
    fun `what was just brought back is not taken by the daily run`() = rigTest { rig ->
        val file = rig.stored(1)
        val ofClip = rig.stored(2)
        val unprotected = rig.stored(3, protected = true)
        val old = rig.stored(4)
        rig.media.remove(listOf(file))
        rig.media.undoRemove(listOf(file))
        val clipId = rig.db.clips().byKey("yt:aaaaaaaaaa2")!!.id
        rig.clips.delete(listOf(clipId))
        rig.clips.undoDelete(listOf(clipId))
        rig.media.setProtected(unprotected, false)
        rig.media.removeForGood { CleanupPolicy.removable(it, CleanupRule.DAYS_7, 0, rig.clock.now()) }
        assertThat(rig.there()).containsExactly(file, ofClip, unprotected)
        assertThat(rig.db.media().uriOf(old)).isNull()
        rig.clock.advanceBy(7 * day)
        rig.media.removeForGood { CleanupPolicy.removable(it, CleanupRule.DAYS_7, 0, rig.clock.now()) }
        assertThat(rig.there()).isEmpty()
    }

    @Test
    fun `a clip that waits for something keeps its files`() = rigTest { rig ->
        val id = rig.stored(1)
        rig.jobs.enqueue(rig.db.clips().byKey("yt:aaaaaaaaaa1")!!.id, JobType.TRANSCRIPT)
        assertThat(rig.media.remove(CleanupPolicy::removableByHand).mediaIds).isEmpty()
        assertThat(rig.there()).containsExactly(id)
    }

    @Test
    fun `undo that comes too late does nothing, and one in time is never overtaken`() = rigTest { rig ->
        val ids = (1..2).map { rig.stored(it) }
        rig.media.remove(ids)
        rig.clock.advanceBy(11_000)
        // Undo of the second while the first is being deleted.
        rig.gallery.beforeDelete = { uri -> if (uri.contains("/${rig.db.clips().byKey("yt:aaaaaaaaaa1")!!.id}-")) rig.media.undoRemove(listOf(ids[1])) }
        assertThat(rig.media.purgeRemoved(rig.clock.now())).isEmpty()
        assertThat(rig.there()).containsExactly(ids[1])
        assertThat(rig.gallery.files).hasSize(1)
        rig.media.undoRemove(listOf(ids[0]))
        assertThat(rig.there()).containsExactly(ids[1])
    }

    @Test
    fun `hidden in the future means the clock was set back, so it goes now`() = rigTest { rig ->
        val id = rig.stored(1)
        rig.media.remove(listOf(id))
        rig.clock.advanceBy(-400 * day)
        rig.media.purgeRemoved(rig.clock.now())
        assertThat(rig.db.media().uriOf(id)).isNull()
        assertThat(rig.gallery.files).isEmpty()
    }

    @Test
    fun `a phone too full to hide a file can still delete it`() = rigTest { rig ->
        val ids = (1..2).map { rig.stored(it) }
        rig.fillPhone("UPDATE ON media_file")
        assertThat(runCatching { rig.media.remove(ids) }.exceptionOrNull()).isInstanceOf(SQLiteFullException::class.java)
        assertThat(rig.there()).isEqualTo(ids)
        assertThat(rig.deleted.removeNow(listOf(ids[0]))).isEmpty()
        assertThat(rig.there()).containsExactly(ids[1])
        // The daily run does the same.
        assertThat(rig.media.removeForGood { CleanupPolicy.removable(it, CleanupRule.DAYS_7, 0, rig.clock.now()) }).isEmpty()
        assertThat(rig.there()).isEmpty()
        assertThat(rig.gallery.files).isEmpty()
    }
}
