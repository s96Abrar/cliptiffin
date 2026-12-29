package app.cliptiffin.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.room.withTransaction
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Platform
import app.cliptiffin.data.db.ClipEntity
import app.cliptiffin.data.db.ClipFtsEntity
import app.cliptiffin.data.db.ClipTiffinDatabase
import app.cliptiffin.data.db.MediaFileEntity
import app.cliptiffin.data.db.TrashEntity
import app.cliptiffin.fakes.FakeClock
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.fakes.FakeMediaTarget
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MediaRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: ClipTiffinDatabase
    private val clock = FakeClock(time = 1_000)
    private val gallery = FakeMediaTarget()
    private val privateFiles = FakeMediaTarget()
    private lateinit var repo: MediaRepository

    @Before
    fun open() {
        db = ClipTiffinDatabase.open(context, "media.db")
        repo = MediaRepository(db, gallery, privateFiles, FakeFreeSpace(1_000), clock)
    }

    @After
    fun close() {
        db.close()
    }

    private suspend fun clip(key: String): Long {
        val id = db.clips().insert(
            ClipEntity(
                mediaKey = "yt:$key", platform = Platform.YOUTUBE, canonicalUrl = "https://www.youtube.com/watch?v=$key",
                originalUrl = "https://youtu.be/$key", needsResolve = false, savedAt = 0,
            ),
        )
        db.clips().insertSearchRow(ClipFtsEntity(id, "", "", ""))
        return id
    }

    private suspend fun file(clipId: Long, uri: String, size: Long = 500, isProt: Boolean = false): Long =
        db.media().insert(
            MediaFileEntity(
                clipId = clipId, kind = MediaKind.VIDEO, uri = uri, inGallery = uri.startsWith("content:"), mime = "video/mp4",
                sizeBytes = size, isProtected = isProt, lastUsedAt = 0, createdAt = 0,
            ),
        )

    @Test
    fun `TC-DEL-1 remove one file and undo`() = runTest {
        val clipId = clip("a")
        val mediaId = file(clipId, "content://fake/a.mp4", size = 500)

        assertThat(repo.remove(listOf(mediaId))).isEqualTo(500L)
        assertThat(db.media().allOfClip(clipId).single().deletedAt).isEqualTo(1_000L)
        assertThat(gallery.calls).isEmpty()

        repo.undoRemove(listOf(mediaId))
        assertThat(db.media().allOfClip(clipId).single().deletedAt).isNull()

        repo.remove(listOf(mediaId))
        clock.advanceBy(1_000)
        repo.purgeRemoved(clock.now())
        assertThat(db.media().allOfClip(clipId)).hasSize(1)
    }

    @Test
    fun `TC-DEL-3 a stuck file stays in the trash`() = runTest {
        val uri = "content://fake/stuck.mp4"
        db.trash().add(listOf(TrashEntity(uri, 0)))
        gallery.stuck += uri

        assertThat(repo.emptyTrash()).containsExactly(uri)
        assertThat(db.trash().all()).containsExactly(uri)

        gallery.stuck.clear()
        assertThat(repo.emptyTrash()).isEmpty()
        assertThat(db.trash().all()).isEmpty()
    }

    @Test
    fun `DATA-2 a new download replaces the file`() = runTest {
        val clipId = clip("a")
        db.media().insert(
            MediaFileEntity(
                clipId = clipId, kind = MediaKind.VIDEO, uri = "content://fake/old.mp4", inGallery = true, mime = "video/mp4",
                sizeBytes = 500, isProtected = true, lastUsedAt = 0, createdAt = 0, deletedAt = 1_000,
            ),
        )
        db.withTransaction {
            db.replaceMedia(
                MediaFileEntity(
                    clipId = clipId, kind = MediaKind.VIDEO, uri = "content://fake/new.mp4", inGallery = true, mime = "video/mp4",
                    sizeBytes = 700, lastUsedAt = 0, createdAt = 2_000,
                ),
            )
        }
        val rows = db.media().allOfClip(clipId)
        assertThat(rows).hasSize(1)
        assertThat(rows.single().uri).isEqualTo("content://fake/new.mp4")
        assertThat(rows.single().isProtected).isTrue()
        assertThat(rows.single().deletedAt).isNull()
        assertThat(db.trash().all()).containsExactly("content://fake/old.mp4")
    }

    @Test
    fun `drop missing forgets a file that was deleted in the gallery`() = runTest {
        val clipId = clip("a")
        file(clipId, "content://fake/gone.mp4")
        repo.dropMissing(clipId)
        assertThat(db.media().allOfClip(clipId)).isEmpty()
    }
}
