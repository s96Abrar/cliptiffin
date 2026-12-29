package app.cliptiffin.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

@Composable
fun ClipTiffinTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    reducedMotion: Boolean = remember { phoneWantsReducedMotion() },
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = if (reducedMotion) ReducedMotion else FullMotion,
        shapes = ClipShapes,
        typography = if (LocalLayoutDirection.current == LayoutDirection.Rtl) ClipTypographyRtl else ClipTypography,
    ) {
        CompositionLocalProvider(
            LocalClipColors provides if (darkTheme) DarkClipColors else LightClipColors,
            LocalReducedMotion provides reducedMotion,
            LocalContentColor provides colors.onBackground,
            content = content,
        )
    }
}
