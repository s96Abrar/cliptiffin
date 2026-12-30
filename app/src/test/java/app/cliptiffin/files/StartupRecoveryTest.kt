package app.cliptiffin.files

import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cliptiffin.core.JobState
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.testing.queueTest
import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StartupRecoveryTest {

    private fun File.old(now: Long, hours: Int) = apply {
        parentFile!!.mkdirs()
        writeText("x")
        check(setLastModified(now - hours * 3_600_000L))
    }

    @Test
    fun `TC-CLN-5 only what belongs to nobody goes`() = queueTest { rig ->
        val now = rig.clock.now()
        val clip = rig.clip(1)
        val waiting = rig.job(clip)
        File(rig.workDirs.dirFor(waiting), "media.136.mp4.part").writeText("half")
        File(rig.workDirs.dirFor(999), "media.136.mp4.part").writeText("half")
        val picture = File(rig.context.filesDir, "thumbs/1-a.jpg").old(now, 5)
        val forgotten = File(rig.context.filesDir, "thumbs/1-b.jpg").old(now, 5)
        val young = File(rig.context.filesDir, "thumbs/1-c.jpg").old(now, 0)
        rig.db.openHelper.writableDatabase.execSQL("UPDATE clip SET thumb_path = 'thumbs/1-a.jpg' WHERE id = $clip")
        val oldExport = File(rig.context.cacheDir, "export/1/a.txt").old(now, 0).parentFile!!.apply { setLastModified(now - 25 * 3_600_000L) }
        val newExport = File(rig.context.cacheDir, "export/2/a.txt").old(now, 0)
        val item = rig.store.createPending(MediaKind.VIDEO, "left.mp4", "video/mp4")

        rig.recovery().run()

        assertThat(rig.folder(waiting).exists()).isTrue()
        assertThat(rig.folder(999).exists()).isFalse()
        assertThat(listOf(picture, forgotten, young, oldExport, newExport).map { it.exists() }).containsExactly(true, false, true, false, true).inOrder()
        assertThat(rig.store.pending).doesNotContain(item)
        assertThat(rig.row(waiting)!!.interruptions).isEqualTo(0)
    }

    @Test
    fun `an unfinished file of a cancelled job goes, and what can't go now is remembered`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        val uri = rig.store.createPending(MediaKind.VIDEO, "left.mp4", "video/mp4")
        rig.store.finish(uri)                                           // killed after finishing: not pending any more
        rig.db.jobs().start(id, rig.clock.now())
        rig.db.jobs().setOutput(id, uri)
        rig.db.jobs().cancel(id, rig.clock.now())
        rig.store.stuck += uri

        rig.recovery().run()
        assertThat(rig.row(id)!!.let { it.state to it.outputUri }).isEqualTo(JobState.CANCELLED to null)
        assertThat(rig.db.trash().all()).containsExactly(uri)

        rig.store.stuck.clear()
        rig.recovery().run()
        assertThat(rig.store.files).isEmpty()
        assertThat(rig.db.trash().all()).isEmpty()
    }

    @Test
    fun `a gallery that doesn't answer stops neither the queue nor the rest`() = queueTest { rig ->
        val id = rig.job(rig.clip(1))
        rig.db.jobs().start(id, rig.clock.now())
        rig.workDirs.dirFor(999)
        rig.store.createPending(MediaKind.VIDEO, "left.mp4", "video/mp4")
        rig.gallery.onStep = { error("no answer") }
        rig.recovery().run()
        assertThat(rig.row(id)!!.state).isEqualTo(JobState.QUEUED)
        assertThat(rig.folder(999).exists()).isFalse()
    }

    @Test
    fun `with a longer time to act, a file whose Undo still shows is kept`() = queueTest { rig ->
        val clip = rig.clip(1)
        val now = rig.clock.now()
        val (_, young) = listOf(61_000L, 30_000L).map { ago ->
            val kind = if (ago > 60_000) MediaKind.VIDEO else MediaKind.AUDIO
            rig.db.media().insert(
                MediaFileEntity(
                    clipId = clip, kind = kind, uri = "content://gone/$ago", inGallery = false, mime = "video/mp4", sizeBytes = 1,
                    lastUsedAt = 1, createdAt = 1, deletedAt = now - ago,
                ),
            )
        }
        val goneClip = rig.clip(2)
        val hiddenClip = rig.clip(3)
        rig.db.clips().hide(listOf(goneClip), now - 61_000)
        rig.db.clips().hide(listOf(hiddenClip), now - 30_000)
        fun left() = rig.db.openHelper.readableDatabase.query("SELECT id FROM media_file").use { rows -> buildList { while (rows.moveToNext()) add(rows.getLong(0)) } }

        rig.recovery(undoMs = 60_000).run()
        assertThat(left()).containsExactly(young)
        assertThat(rig.db.clips().byId(goneClip)).isNull()
        assertThat(rig.db.clips().byId(hiddenClip)).isNotNull()

        rig.recovery().run()
        assertThat(left()).isEmpty()
        assertThat(rig.db.clips().byId(hiddenClip)).isNull()
    }
}
