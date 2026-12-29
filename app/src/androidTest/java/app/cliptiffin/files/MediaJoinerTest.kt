package app.cliptiffin.files

import androidx.core.net.toUri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.ClipTiffinApp
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MediaKind
import app.cliptiffin.core.Outcome
import app.cliptiffin.fakes.FakeFreeSpace
import app.cliptiffin.testing.assertPlays
import app.cliptiffin.testing.sample
import com.google.common.truth.Truth.assertThat
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** TC-ENG-5: Android's own extractor and muxer. The files come from scripts/make-samples.sh. */
@RunWith(AndroidJUnit4::class)
class MediaJoinerTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val container = (context.applicationContext as ClipTiffinApp).container
    private val folder = File(context.cacheDir, "joiner-test")
    private val space = FakeFreeSpace()
    private val joiner = AndroidMediaJoiner(space, container.dispatchers)
    private val out get() = File(folder, "out.mp4")

    @Before
    fun make() {
        folder.deleteRecursively()
        folder.mkdirs()
    }

    @After
    fun remove() {
        folder.deleteRecursively()
    }

    private suspend fun join(video: File?, audio: File?) = RandomAccessFile(out, "rw").use { joiner.join(video, audio, it.fd) }
    private fun file(name: String) = sample(name, File(folder, name))

    @Test
    fun TC_ENG_5_two_files_straight_into_a_gallery_item() = runTest {
        val uri = container.gallery.createPending(MediaKind.VIDEO, "joiner test.mp4", "video/mp4")
        try {
            val joined = container.gallery.write(uri) { joiner.join(file("sample-video.mp4"), file("sample-audio.m4a"), it) }
            assertThat(container.gallery.finish(uri)).isGreaterThan(10_000L)
            val media = (joined as Outcome.Ok).value
            assertThat(media.height to media.hasAudio).isEqualTo(180 to true)
            assertThat(media.durationMs!!).isIn(3_700L..4_300L)
            assertPlays(uri.toUri(), hasPicture = true, hasSound = true)
        } finally {
            container.gallery.delete(uri)
        }
    }

    @Test
    fun TC_ENG_5_a_picture_without_sound() = runTest {
        val joined = join(file("sample-video.mp4"), null) as Outcome.Ok
        assertThat(joined.value.hasAudio).isFalse()
        assertPlays(out.toUri(), hasPicture = true, hasSound = false)
    }

    @Test
    fun TC_ENG_5_one_file_with_both_and_sound_alone() = runTest {
        val whole = file("sample-whole.mp4")
        assertThat((join(whole, null) as Outcome.Ok).value.hasAudio).isTrue()
        assertPlays(out.toUri(), hasPicture = true, hasSound = true)
        out.delete()
        val sound = (join(null, whole) as Outcome.Ok).value
        assertThat(sound.height to sound.hasAudio).isEqualTo(null to true)
        assertPlays(out.toUri(), hasPicture = false, hasSound = true)
    }

    /** For a transcript: from an address, as a stored file has one, and from both kinds of place. */
    @Test
    fun TC_TRN_1_the_sound_of_a_stored_video() = runTest {
        val bytes = file("sample-whole.mp4").readBytes()
        for (target in listOf(container.gallery, container.privateFiles)) {
            val uri = target.createPending(MediaKind.VIDEO, "sound test.mp4", "video/mp4")
            try {
                target.write(uri) { fd -> FileOutputStream(fd).write(bytes) }
                target.finish(uri)
                out.delete()
                val sound = target.read(uri) { from -> RandomAccessFile(out, "rw").use { joiner.sound(from, it.fd) } } as Outcome.Ok
                assertThat(sound.value.height to sound.value.hasAudio).isEqualTo(null to true)
                assertPlays(out.toUri(), hasPicture = false, hasSound = true)
            } finally {
                target.delete(uri)
            }
            assertThat(target.read(uri) { "still there" }).isNull()
        }
    }

    @Test
    fun TC_ENG_5_damaged_files() = runTest {
        val noise = File(folder, "noise").apply { writeBytes(ByteArray(20_000) { (it * 31).toByte() }) }
        for ((video, audio) in listOf(noise to file("sample-audio.m4a"), file("sample-video.mp4") to noise, null to file("sample-video.mp4"))) {
            assertThat((join(video, audio) as Outcome.Err).error.code).isEqualTo(ErrorCode.MERGE_FAILED)
        }
        space.bytes = 1_000_000
        assertThat((join(noise, null) as Outcome.Err).error.code).isEqualTo(ErrorCode.STORAGE_FULL)
    }

    @Test
    fun TC_ENG_5_cut_short() = runTest {
        // The index comes first and promises four seconds; half of the data is missing.
        val whole = file("sample-whole.mp4")
        RandomAccessFile(whole, "rw").use { it.setLength(it.length() / 2) }
        assertThat((join(whole, null) as Outcome.Err).error.code).isEqualTo(ErrorCode.MERGE_FAILED)
    }
}
