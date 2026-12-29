package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.cliptiffin.matchesLooks
import app.cliptiffin.ui.Samples
import app.cliptiffin.ui.theme.ClipTiffinTheme
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config

/** One round of tests per part of [gallery]. The window is very tall, so nothing is squeezed at 200 %. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(qualifiers = "+h3000dp")
class ComponentGalleryTest(private val item: GalleryItem) {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun pictures() = Samples.loadPicturesAtOnce()

    @Test
    fun `TC-UI-1 TC-A11Y-5 looks as approved`() = compose.matchesLooks("component-${item.name}", sheet = item.name == "sheet") { item.content() }

    @Test
    fun `TC-A11Y-2 everything to tap is 48 dp`() {
        show(1f)
        compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { node ->
            val touch = node.touchBoundsInRoot
            val least = with(compose.density) { 48.dp.toPx() } - 0.5f
            assertWithMessage("width of ${node.config}").that(touch.width).isAtLeast(least)
            assertWithMessage("height of ${node.config}").that(touch.height).isAtLeast(least)
        }
    }

    @Test
    fun `TC-A11Y-2 passes Android's accessibility checks`() {
        compose.enableAccessibilityChecks()
        show(1f)
        compose.onRoot().tryPerformAccessibilityChecks()
    }

    @Test
    fun `TC-A11Y-3 nothing is cut off at 200 percent`() {
        show(2f)
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!(results)
            results.forEach {
                val text = it.layoutInput.text
                val lines = 0 until it.lineCount
                // Not hasVisualOverflow: it also counts parts of a pixel lost by rounding, so it is true for every text.
                val cut = lines.any(it::isLineEllipsized) || it.multiParagraph.didExceedMaxLines ||
                    it.multiParagraph.height > it.size.height + 1 || lines.any { line -> it.getLineRight(line) - it.getLineLeft(line) > it.size.width + 1 }
                // A made-up title of over 100 letters may still end in dots.
                if (text.length < 100) assertWithMessage("$text").that(cut).isFalse()
            }
        }
    }

    private fun show(fontScale: Float) = compose.setContent {
        DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(fontScale)) {
            ClipTiffinTheme(darkTheme = false, reducedMotion = true) { Box(Modifier.width(412.dp)) { item.content() } }
        }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun items() = gallery
    }
}
