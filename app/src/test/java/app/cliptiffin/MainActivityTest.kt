package app.cliptiffin

import android.animation.ValueAnimator
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import app.cliptiffin.ui.theme.phoneWantsReducedMotion
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MainActivityTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `TC-LIB-4 the chosen tab survives when Android makes the activity again`() {
        compose.onNode(hasText("Downloads") and hasClickAction()).performClick()
        compose.activityRule.scenario.recreate()
        compose.onNode(hasText("Downloads") and isHeading()).assertIsDisplayed()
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
