package app.cliptiffin.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontStyle as PlatformFontStyle
import androidx.compose.material3.Typography
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import app.cliptiffin.R

// Design brief section 5.1.

/**
 * One weight of the bundled variable font. Built by hand instead of with Compose's Font(resource), because that
 * calls every typeface "regular" inside, and Android then takes regular letters for Bangla in a bold title.
 */
private class SchibstedFont(override val weight: FontWeight) : AndroidFont(
    loadingStrategy = FontLoadingStrategy.Blocking,
    typefaceLoader = Loader,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
) {
    override val style: FontStyle = FontStyle.Normal

    private object Loader : TypefaceLoader {
        override fun loadBlocking(context: Context, font: AndroidFont): Typeface {
            val weight = font.weight.weight
            val file = PlatformFont.Builder(context.resources, R.font.schibsted_grotesk)
                .setWeight(weight)
                .setFontVariationSettings("'wght' $weight")
                .build()
            return Typeface.CustomFallbackBuilder(PlatformFontFamily.Builder(file).build())
                .setStyle(PlatformFontStyle(weight, PlatformFontStyle.FONT_SLANT_UPRIGHT))
                .setSystemFallback("sans-serif")
                .build()
        }

        override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface = loadBlocking(context, font)
    }
}

/** One variable file, four weights. Scripts it doesn't have, such as Bangla, come from the phone's own fonts. */
val SchibstedGrotesk = FontFamily(
    SchibstedFont(FontWeight.Normal),
    SchibstedFont(FontWeight.Medium),
    SchibstedFont(FontWeight.SemiBold),
    SchibstedFont(FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight, align: TextAlign, lineBreak: LineBreak = LineBreak.Simple) = TextStyle(
    fontFamily = SchibstedGrotesk,
    fontSize = size.sp,
    lineHeight = line.sp,
    fontWeight = weight,
    letterSpacing = 0.sp,
    textDirection = TextDirection.Content,
    lineBreak = lineBreak,
    textAlign = align,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    // Minimum lets a taller script push its line apart. Without it Bangla vowel signs are cut off.
    lineHeightStyle = LineHeightStyle(
        LineHeightStyle.Alignment.Center,
        LineHeightStyle.Trim.None,
        LineHeightStyle.Mode.Minimum,
    ),
)

/**
 * All text starts at the side the screen starts. TextAlign.Start would follow the words instead, so a long
 * English title in an Arabic layout would stand on the wrong side.
 */
private fun typography(align: TextAlign): Typography {
    val displayLarge = style(44, 52, FontWeight.Bold, align, LineBreak.Heading)
    val displaySmall = style(40, 46, FontWeight.Bold, align, LineBreak.Heading)
    val headlineLarge = style(32, 40, FontWeight.Bold, align, LineBreak.Heading)
    val headlineMedium = style(28, 36, FontWeight.Bold, align, LineBreak.Heading)
    val headlineSmall = style(24, 32, FontWeight.Bold, align, LineBreak.Heading)
    val titleLarge = style(22, 28, FontWeight.Bold, align, LineBreak.Heading)
    val titleMedium = style(16, 22, FontWeight.SemiBold, align)
    val titleSmall = style(14, 20, FontWeight.SemiBold, align)
    val bodyLarge = style(16, 26, FontWeight.Normal, align)
    val bodyMedium = style(14, 20, FontWeight.Normal, align)
    val bodySmall = style(13, 18, FontWeight.Normal, align)
    val labelLarge = style(15, 20, FontWeight.SemiBold, align)
    val labelMedium = style(13, 18, FontWeight.SemiBold, align)
    val labelSmall = style(12, 16, FontWeight.Medium, align)

    return Typography(
        displayLarge = displayLarge,
        displayMedium = displayLarge,
        displaySmall = displaySmall,
        headlineLarge = headlineLarge,
        headlineMedium = headlineMedium,
        headlineSmall = headlineSmall,
        titleLarge = titleLarge,
        titleMedium = titleMedium,
        titleSmall = titleSmall,
        bodyLarge = bodyLarge,
        bodyMedium = bodyMedium,
        bodySmall = bodySmall,
        labelLarge = labelLarge,
        labelMedium = labelMedium,
        labelSmall = labelSmall,
        displayLargeEmphasized = displayLarge,
        displayMediumEmphasized = displayLarge,
        displaySmallEmphasized = displaySmall,
        headlineLargeEmphasized = headlineLarge,
        headlineMediumEmphasized = headlineMedium,
        headlineSmallEmphasized = headlineSmall,
        titleLargeEmphasized = titleLarge,
        titleMediumEmphasized = titleMedium,
        titleSmallEmphasized = titleSmall,
        bodyLargeEmphasized = bodyLarge,
        bodyMediumEmphasized = bodyMedium,
        bodySmallEmphasized = bodySmall,
        labelLargeEmphasized = labelLarge,
        labelMediumEmphasized = labelMedium,
        labelSmallEmphasized = labelSmall,
    )
}

internal val ClipTypography = typography(TextAlign.Left)
internal val ClipTypographyRtl = typography(TextAlign.Right)

/** Bold version for a selected navigation label and the length chip. */
fun TextStyle.strong(): TextStyle = copy(fontWeight = FontWeight.Bold)

/** Slightly tighter, for the three largest styles. Only Latin letters: other scripts would touch. */
fun TextStyle.tightFor(text: String): TextStyle =
    if (text.all { it.code < 0x250 || it in '\u2010'..'\u2026' }) copy(letterSpacing = (-0.5).sp) else this
