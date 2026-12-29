package app.cliptiffin.files

import android.content.ContentValues
import android.net.Uri
import android.provider.MediaStore
import android.system.Os
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import app.cliptiffin.core.MediaKind
import app.cliptiffin.watch.WatchEvent
import app.cliptiffin.testing.CleanApp
import app.cliptiffin.testing.stored
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Removing files for good, with this phone's real gallery, the app's own folder, WorkManager's worker and the Keystore. */
@RunWith(AndroidJUnit4::class)
class CleanupDeviceTest {
    @get:Rule val clean = CleanApp()
    private val container get() = clean.app.container
    private val day = 24 * 3_600_000L

    @After
    fun tidyUp() = runTest {
        container.mediaRepository.deleteAll()
        clean.firstRun(done = false)
    }

    private suspend fun uri(clip: Long) = container.database.media().allOfClip(clip).single().uri

    /** As if everything that has been done with these clips had been done eight days ago. */
    private fun eightDaysPass() = container.database.openHelper.writableDatabase.run {
        execSQL("UPDATE clip SET watched_at = watched_at - ${8 * day}")
        execSQL("UPDATE media_file SET last_used_at = last_used_at - ${8 * day}")
    }

    @Test
    fun TC_CLN_1_the_daily_worker_removes_real_files() = runTest {
        val inGallery = clean.stored(ByteArray(50_000) { 1 }, inGallery = true, key = "aaaaaaaaaa1", title = "Watched, gallery")
        val inside = clean.stored(ByteArray(50_000) { 2 }, key = "aaaaaaaaaa2", title = "Watched, private")
        val kept = clean.stored(ByteArray(50_000) { 3 }, inGallery = true, key = "aaaaaaaaaa3", title = "Protected")
        val unwatched = clean.stored(ByteArray(50_000) { 4 }, inGallery = true, key = "aaaaaaaaaa4", title = "Not watched")
        val used = clean.stored(ByteArray(50_000) { 5 }, inGallery = true, key = "aaaaaaaaaa5", title = "Shared today")
        val all = listOf(inGallery, inside, kept, unwatched, used).associateWith { uri(it) }
        container.clipRepository.watch(listOf(inGallery, inside, kept, used), WatchEvent.SET_WATCHED)
        container.mediaRepository.setProtected(container.database.media().allOfClip(kept).single().id, true)
        eightDaysPass()
        container.mediaRepository.touch(container.database.media().allOfClip(used).single().id)

        // A player that is in the middle of it keeps what it opened, to the end.
        val player = clean.app.contentResolver.openInputStream(Uri.parse(all.getValue(inGallery)))!!
        val firstByte = player.read()
        container.cleanup.switchOn(alsoOlder = true)
        assertThat(TestListenableWorkerBuilder<CleanupWorker>(clean.app).build().startWork().get()).isEqualTo(ListenableWorker.Result.success())

        assertThat(container.gallery.exists(all.getValue(inGallery))).isFalse()
        assertThat(container.privateFiles.exists(all.getValue(inside))).isFalse()
        for (clip in listOf(kept, unwatched, used)) assertThat(container.gallery.exists(all.getValue(clip))).isTrue()
        assertThat(container.mediaRepository.files().first().map { it.clipTitle }).containsExactly("Protected", "Not watched", "Shared today")
        assertThat(container.clipRepository.clip(inGallery).first()).isNotNull()
        assertThat(firstByte + player.use { it.readBytes() }.size).isEqualTo(1 + 49_999)
    }

    /**
     * Everything but the last call: emptying the app's storage ends the process, and this test with it. That call is Android's,
     * and is looked at on the installed app (docs/phases/phase-9.md).
     */
    @Test
    fun TC_SET_4_delete_everything() = runTest {
        val inGallery = clean.stored(ByteArray(50_000) { 1 }, inGallery = true, key = "aaaaaaaaaa1", title = "Gallery video")
        val sound = clean.stored(ByteArray(50_000) { 2 }, MediaKind.AUDIO, inGallery = true, key = "aaaaaaaaaa2", title = "Gallery sound")
        val inside = clean.stored(ByteArray(50_000) { 3 }, key = "aaaaaaaaaa3", title = "Private")
        val files = listOf(inGallery, sound, inside).map { uri(it) }
        // One the library doesn't know any more, and one that was being written.
        val forgotten = container.gallery.createPending(MediaKind.VIDEO, "forgotten aaaaaaaaaa4.mp4", "video/mp4")
        container.gallery.write(forgotten) { fd -> Os.write(fd, ByteArray(9), 0, 9) }
        container.gallery.finish(forgotten)
        val halfWritten = container.gallery.createPending(MediaKind.VIDEO, "half aaaaaaaaaa5.mp4", "video/mp4")
        container.gallery.write(halfWritten) { fd -> Os.write(fd, ByteArray(9), 0, 9) }
        // Made by the same app in a folder that isn't its own, as "save as" does it: not one of the downloads.
        val elsewhere = clean.app.contentResolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI, ContentValues().apply { put(MediaStore.Downloads.DISPLAY_NAME, "cliptiffin-library-test.json") },
        )!!
        clean.app.contentResolver.openOutputStream(elsewhere)!!.use { it.write(1) }
        container.serviceKeys.write("gsk_testTESTtest")

        var cleared = 0
        val wiper = AppWiper(container.downloadQueue, container.jobRepository, container.mediaRepository, container.serviceKeys, forgetPlans = {}, clearData = { cleared++; true })
        try {
            assertThat(wiper.deleteEverything(evenIfFilesRemain = false)).isEqualTo(WipeResult.Closing)
            assertThat(cleared).isEqualTo(1)
            for (file in files + forgotten + halfWritten) {
                assertThat(container.gallery.exists(file) || container.privateFiles.exists(file)).isFalse()
            }
            assertThat(container.gallery.allUris() + container.gallery.pendingUris() + container.privateFiles.allUris()).isEmpty()
            assertThat(container.serviceKeys.read()).isNull()
            assertThat(clean.app.contentResolver.openInputStream(elsewhere)!!.use { it.read() }).isEqualTo(1)
        } finally {
            clean.app.contentResolver.delete(elsewhere, null, null)
            container.serviceKeys.clear()
        }
    }
}
