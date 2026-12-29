package app.cliptiffin.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Only the roles the placeholder uses, from design brief section 4. Step P2.1 replaces this file. */
private val LightColors = lightColorScheme(
    primary = Color(0xFF17191E),
    onPrimary = Color(0xFFF4F5F7),
    background = Color(0xFFF4F5F7),
    onBackground = Color(0xFF17191E),
    surface = Color(0xFFF4F5F7),
    onSurface = Color(0xFF17191E),
    onSurfaceVariant = Color(0xFF545A65),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFECEEF2),
    onPrimary = Color(0xFF17191E),
    background = Color(0xFF101216),
    onBackground = Color(0xFFECEEF2),
    surface = Color(0xFF101216),
    onSurface = Color(0xFFECEEF2),
    onSurfaceVariant = Color(0xFFA9B0BC),
)

@Composable
fun ClipTiffinTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
}
