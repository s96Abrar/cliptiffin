package app.cliptiffin.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemeTest {

    private val schemes = listOf(Triple("light", LightColors, LightClipColors), Triple("dark", DarkColors, DarkClipColors))

    @Test
    fun `TC-UI-3 no role is purple`() {
        schemes.forEach { (name, scheme, _) ->
            val roles = roles(scheme)
            assertWithMessage("roles found by reflection").that(roles.size).isAtLeast(48)
            roles.forEach { (role, color) ->
                val hsv = FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
                assertWithMessage("$name $role").that(hsv[0] in 240f..330f && hsv[1] > 0.10f).isFalse()
            }
        }
    }

    @Test
    fun `TC-A11Y-1 every pair of brief 4_1 has enough contrast`() {
        schemes.forEach { (name, s, c) ->
            val white = Color.White
            val tintWorst = (if (name == "light") Color.Black else white).copy(alpha = 0.12f).compositeOver(s.background)
            val pairs = buildList {
                for (background in listOf(s.background, s.surface, c.raised, s.surfaceContainerLow, s.surfaceContainer, s.surfaceContainerHigh, s.surfaceContainerHighest)) {
                    add(Pair3("onSurface", s.onSurface, background, 4.5))
                    add(Pair3("onSurfaceVariant", s.onSurfaceVariant, background, 4.5))
                }
                add(Pair3("onPrimary", s.onPrimary, s.primary, 4.5))
                add(Pair3("onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer, 4.5))
                add(Pair3("onStored", c.onStored, c.stored, 4.5))
                add(Pair3("storedSupport", c.storedSupport, c.stored, 4.5))
                add(Pair3("onSecondary", s.onSecondary, s.secondary, 4.5))
                add(Pair3("onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer, 4.5))
                add(Pair3("onTertiary", s.onTertiary, s.tertiary, 4.5))
                add(Pair3("onTertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer, 4.5))
                add(Pair3("onError", s.onError, s.error, 4.5))
                add(Pair3("onErrorContainer", s.onErrorContainer, s.errorContainer, 4.5))
                for (background in listOf(s.background, s.surface, c.raised, s.surfaceContainer, s.surfaceContainerHigh)) add(Pair3("error", s.error, background, 4.5))
                add(Pair3("onSurface on workingFill", s.onSurface, c.workingFill, 4.5))
                add(Pair3("workingSupport on workingFill", c.workingSupport, c.workingFill, 4.5))
                add(Pair3("workingSupport on raised", c.workingSupport, c.raised, 4.5))
                for (background in listOf(c.workingFill, c.raised, s.surfaceContainerHigh, s.background, s.surface)) {
                    add(Pair3("tertiary", s.tertiary, background, 3.0))
                    add(Pair3("workingEdge", c.workingEdge, background, 3.0))
                }
                add(Pair3("inverseOnSurface", s.inverseOnSurface, s.inverseSurface, 4.5))
                add(Pair3("inversePrimary", s.inversePrimary, s.inverseSurface, 4.5))
                add(Pair3("inversePrimary on snackbarAction", s.inversePrimary, c.snackbarAction, 4.5))
                for (background in listOf(s.background, s.surface, c.raised, s.surfaceContainerHigh, s.surfaceContainerHighest)) add(Pair3("outline", s.outline, background, 3.0))
                for (background in listOf(s.background, s.surface, c.raised, s.surfaceContainerHigh)) add(Pair3("primary", s.primary, background, 3.0))
                add(Pair3("stored beside storageAudio", c.stored, c.storageAudio, 3.0))
                add(Pair3("storageAudio on raised", c.storageAudio, c.raised, 3.0))
                add(Pair3("onPrimary at 80 %", s.onPrimary.copy(alpha = 0.8f).compositeOver(s.primary), s.primary, 4.5))
                add(Pair3("onSurfaceVariant on the picture's tint", s.onSurfaceVariant, tintWorst, 4.5))
                add(Pair3("text on a chip", c.onPicture, c.pictureChip.compositeOver(white), 4.5))
                add(Pair3("icon on a picture button", c.onPicture, c.pictureButton.compositeOver(white), 3.0))
                // The floating bar, over the darkest and the brightest picture there can be.
                for (behind in listOf(Color.Black, white)) {
                    add(Pair3("words on the bar", s.onSurface, c.bar.compositeOver(behind), 4.5))
                    add(Pair3("words on the bar without blur", s.onSurface, c.barSolid.compositeOver(behind), 4.5))
                }
                // The hero's gradient, 70 % black fading out over 120 dp, 28 dp from the top.
                add(Pair3("status bar on the hero", white, Color.Black.copy(alpha = 0.7f * (1 - 28f / 120f)).compositeOver(white), 4.5))
            }
            pairs.forEach { assertWithMessage("$name ${it.name} on ${it.background}").that(contrast(it.foreground, it.background)).isAtLeast(it.needed) }
        }
    }

    private class Pair3(val name: String, val foreground: Color, val background: Color, val needed: Double)

    /** WCAG 2. [luminance] is exactly its relative luminance. */
    private fun contrast(a: Color, b: Color): Double {
        val (light, dark) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    /** Every colour of the scheme, also ones a later Material version adds. */
    private fun roles(scheme: ColorScheme): Map<String, Color> = scheme.javaClass.declaredFields
        .filter { it.type == Long::class.javaPrimitiveType }
        .associate { it.isAccessible = true; it.name to Color(it.getLong(scheme).toULong()) }
}
