package app.cliptiffin

import android.animation.ValueAnimator
import android.content.Intent
import android.net.Uri
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.SaveResult
import app.cliptiffin.data.db.MediaFileEntity
import java.io.File
import kotlinx.coroutines.test.runTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import app.cliptiffin.core.JobType
import app.cliptiffin.testing.NoRealWork
import app.cliptiffin.ui.theme.phoneWantsReducedMotion
import com.google.common.truth.Truth.assertThat
import org.robolectric.Shadows.shadowOf
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {

    @get:Rule(order = 0)
    val work = NoRealWork()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private fun wait(what: SemanticsMatcher) = compose.waitUntil(10_000) { compose.onAllNodes(what).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `TC-LIB-4 the chosen tab survives when Android makes the activity again`() {
        wait(hasText("Start"))
        compose.onNode(hasText("Start")).performClick()
        wait(hasText("Downloads"))
        compose.onNode(hasText("Downloads") and hasClickAction()).performClick()
        compose.activityRule.scenario.recreate()
        wait(hasText("Downloads") and isHeading())
    }

    @Test
    fun `a tap on a notification opens the downloads, also while the app is open`() {
        wait(hasText("Start"))
        compose.onNode(hasText("Start")).performClick()
        wait(hasText("Downloads"))
        val activity = compose.activity
        val first = activity.intent
        compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, MainActivity.openingDownloads(activity))
            activity.intent = first                                     // the rule knows the activity by its intent
        }
        wait(hasText("Downloads") and isHeading())
    }

    /** Any app can send this activity an intent. It must not be able to make the phone play or share something. */
    @Test
    fun `TC-SEC-4 play and share only count through the door that is not exported`() {
        val app = compose.activity
        for (own in listOf(MainActivity.playing(app, 3, soundOnly = false), MainActivity.sharing(app, 3, JobType.VIDEO), MainActivity.reading(app, 3), MainActivity.sharing(app, 3, JobType.TRANSCRIPT))) {
            assertThat(MainActivity.read(own)).isNotEqualTo(Opening.Clip(3))
            assertThat(MainActivity.read(Intent(own).setClass(app, MainActivity::class.java))).isEqualTo(Opening.Clip(3))
        }
        assertThat(MainActivity.read(MainActivity.playing(app, 3, soundOnly = true))).isEqualTo(Opening.Play(3, soundOnly = true))
        assertThat(MainActivity.read(MainActivity.sharing(app, 3, JobType.AUDIO))).isEqualTo(Opening.Share(3, JobType.AUDIO))
        assertThat(MainActivity.read(MainActivity.reading(app, 3))).isEqualTo(Opening.Read(3))
        assertThat(MainActivity.read(MainActivity.sharing(app, 3, JobType.TRANSCRIPT))).isEqualTo(Opening.Share(3, JobType.TRANSCRIPT))
        assertThat(MainActivity.read(MainActivity.openingDownloads(app))).isEqualTo(Opening.Downloads)
        assertThat(MainActivity.read(Intent())).isNull()
        assertThat(MainActivity.read(MainActivity.openingClip(app, -1))).isNull()
    }

    /** The notification's "Play": the phone's player opens, and under it is the clip's page. */
    @Test
    fun `TC-SHR-5 Play in a notification shows the clip and opens the file in another app`() {
        wait(hasText("Start"))
        val activity = compose.activity
        val container = (activity.application as ClipTiffinApp).container
        app.cliptiffin.testing.forgetProviderFolders()
        var id = 0L
        runTest {
            id = (container.clipRepository.save("https://youtu.be/aaaaaaaaaa1") as SaveResult.Saved).clipId
            val file = File(activity.filesDir, "media/1.mp4").apply { parentFile!!.mkdirs(); writeText("x") }
            container.database.media().insert(
                MediaFileEntity(clipId = id, kind = MediaKind.VIDEO, uri = Uri.fromFile(file).toString(), inGallery = false, mime = "video/mp4", sizeBytes = 1, lastUsedAt = 0, createdAt = 0),
            )
        }
        val own = activity.intent
        compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, MainActivity.playing(activity, id, soundOnly = false))
            activity.intent = own
        }
        var started: Intent? = null
        compose.waitUntil(15_000) {
            compose.waitForIdle()                                       // the looper runs what waits for the main thread
            started = started ?: shadowOf(activity).nextStartedActivity
            started != null
        }
        assertThat(started!!.action).isEqualTo(Intent.ACTION_VIEW)
        assertThat(started!!.type).isEqualTo("video/mp4")
        wait(hasText("Play") and hasClickAction())
    }

    /** Share in the notification of another clip, while the share sheet of one is still open: the wrong file could be sent. */
    @Test
    fun `TC-SHR-5 a second notification's Share shows the second clip, not the sheet that was open`() {
        wait(hasText("Start"))
        val activity = compose.activity
        val container = (activity.application as ClipTiffinApp).container
        suspend fun clip(n: Int, bytes: Long): Long {
            val id = (container.clipRepository.save("https://youtu.be/aaaaaaaaaa$n") as SaveResult.Saved).clipId
            val file = File(activity.filesDir, "media/$n.mp4").apply { parentFile!!.mkdirs(); writeText("x") }
            container.database.media().insert(
                MediaFileEntity(clipId = id, kind = MediaKind.VIDEO, uri = Uri.fromFile(file).toString(), inGallery = false, mime = "video/mp4", sizeBytes = bytes, lastUsedAt = 0, createdAt = 0),
            )
            return id
        }
        var first = 0L
        var second = 0L
        runTest {
            first = clip(1, 111_000_000)
            second = clip(2, 222_000_000)
        }
        val started = activity.intent
        fun tapShare(id: Long) = compose.runOnUiThread {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(activity, MainActivity.sharing(activity, id, JobType.VIDEO))
            activity.intent = started
        }

        tapShare(first)
        wait(hasText("111 MB", substring = true))
        tapShare(second)
        wait(hasText("222 MB", substring = true))
        compose.onNode(hasText("111 MB", substring = true)).assertDoesNotExist()
    }

    @Test
    fun `TC-UI-4 animator scale 0 means reduced motion`() {
        setAnimatorScale(1f)
        assertThat(phoneWantsReducedMotion()).isFalse()
        setAnimatorScale(0f)
        assertThat(phoneWantsReducedMotion()).isTrue()
    }

    @After
    fun moveAgain() = setAnimatorScale(1f)

    /** What Android does when "Remove animations" is switched. The method is hidden from apps. */
    private fun setAnimatorScale(scale: Float) {
        ValueAnimator::class.java.getDeclaredMethod("setDurationScale", Float::class.javaPrimitiveType).invoke(null, scale)
    }
}
