package app.cliptiffin

import android.animation.ValueAnimator
import android.content.Intent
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
        for (own in listOf(MainActivity.playing(app, 3, soundOnly = false), MainActivity.sharing(app, 3, JobType.VIDEO))) {
            assertThat(MainActivity.read(own)).isNotEqualTo(Opening.Clip(3))
            assertThat(MainActivity.read(Intent(own).setClass(app, MainActivity::class.java))).isEqualTo(Opening.Clip(3))
        }
        assertThat(MainActivity.read(MainActivity.playing(app, 3, soundOnly = true))).isEqualTo(Opening.Play(3, soundOnly = true))
        assertThat(MainActivity.read(MainActivity.sharing(app, 3, JobType.AUDIO))).isEqualTo(Opening.Share(3, JobType.AUDIO))
        assertThat(MainActivity.read(MainActivity.openingDownloads(app))).isEqualTo(Opening.Downloads)
        assertThat(MainActivity.read(Intent())).isNull()
        assertThat(MainActivity.read(MainActivity.openingClip(app, -1))).isNull()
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
