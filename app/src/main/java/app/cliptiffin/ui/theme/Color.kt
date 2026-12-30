package app.cliptiffin.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Design brief section 4. Every role is set, so nothing falls back to Material's own colours.

val LightColors: ColorScheme = lightColorScheme(
    primary = Color(0xFF17191E),
    onPrimary = Color(0xFFF4F5F7),
    primaryContainer = Color(0xFFFFC83D),
    onPrimaryContainer = Color(0xFF2A1F00),
    inversePrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF545A65),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE8EAEE),
    onSecondaryContainer = Color(0xFF17191E),
    tertiary = Color(0xFF6E5000),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE9AD),
    onTertiaryContainer = Color(0xFF4D3B00),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFBE4E1),
    onErrorContainer = Color(0xFF5F1410),
    background = Color(0xFFF4F5F7),
    surface = Color(0xFFF4F5F7),
    onBackground = Color(0xFF17191E),
    onSurface = Color(0xFF17191E),
    surfaceVariant = Color(0xFFE8EAEE),
    onSurfaceVariant = Color(0xFF545A65),
    surfaceTint = Color(0xFFF4F5F7),
    inverseSurface = Color(0xFF17191E),
    inverseOnSurface = Color(0xFFF4F5F7),
    outline = Color(0xFF757B87),
    outlineVariant = Color(0xFFCDD1D9),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFDFE2E8),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFBFC),
    surfaceContainer = Color(0xFFEFF1F4),
    surfaceContainerHigh = Color(0xFFE8EAEE),
    surfaceContainerHighest = Color(0xFFDFE2E8),
    primaryFixed = Color(0xFFFFC83D),
    primaryFixedDim = Color(0xFFF0B72A),
    onPrimaryFixed = Color(0xFF2A1F00),
    onPrimaryFixedVariant = Color(0xFF4D3B00),
    secondaryFixed = Color(0xFFE8EAEE),
    secondaryFixedDim = Color(0xFFCDD1D9),
    onSecondaryFixed = Color(0xFF17191E),
    onSecondaryFixedVariant = Color(0xFF545A65),
    tertiaryFixed = Color(0xFFFFE9AD),
    tertiaryFixedDim = Color(0xFFFFC83D),
    onTertiaryFixed = Color(0xFF2A1F00),
    onTertiaryFixedVariant = Color(0xFF4D3B00),
)

val DarkColors: ColorScheme = darkColorScheme(
    primary = Color(0xFFECEEF2),
    onPrimary = Color(0xFF17191E),
    primaryContainer = Color(0xFFFFC83D),
    onPrimaryContainer = Color(0xFF2A1F00),
    inversePrimary = Color(0xFF101216),
    secondary = Color(0xFFA9B0BC),
    onSecondary = Color(0xFF17191E),
    secondaryContainer = Color(0xFF262A33),
    onSecondaryContainer = Color(0xFFECEEF2),
    tertiary = Color(0xFFFFC83D),
    onTertiary = Color(0xFF2A1F00),
    tertiaryContainer = Color(0xFF4D3D12),
    onTertiaryContainer = Color(0xFFFFE9AD),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF4A1F1B),
    errorContainer = Color(0xFF4A1F1B),
    onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF101216),
    surface = Color(0xFF101216),
    onBackground = Color(0xFFECEEF2),
    onSurface = Color(0xFFECEEF2),
    surfaceVariant = Color(0xFF262A33),
    onSurfaceVariant = Color(0xFFA9B0BC),
    surfaceTint = Color(0xFF101216),
    inverseSurface = Color(0xFFECEEF2),
    inverseOnSurface = Color(0xFF17191E),
    outline = Color(0xFF8B93A1),
    outlineVariant = Color(0xFF333843),
    scrim = Color(0xFF000000),
    surfaceBright = Color(0xFF30353F),
    surfaceDim = Color(0xFF0B0D10),
    surfaceContainerLowest = Color(0xFF0B0D10),
    surfaceContainerLow = Color(0xFF191C22),
    surfaceContainer = Color(0xFF1E2128),
    surfaceContainerHigh = Color(0xFF262A33),
    surfaceContainerHighest = Color(0xFF30353F),
    primaryFixed = Color(0xFFFFC83D),
    primaryFixedDim = Color(0xFFF0B72A),
    onPrimaryFixed = Color(0xFF2A1F00),
    onPrimaryFixedVariant = Color(0xFF4D3B00),
    secondaryFixed = Color(0xFFE8EAEE),
    secondaryFixedDim = Color(0xFFCDD1D9),
    onSecondaryFixed = Color(0xFF17191E),
    onSecondaryFixedVariant = Color(0xFF545A65),
    tertiaryFixed = Color(0xFFFFE9AD),
    tertiaryFixedDim = Color(0xFFFFC83D),
    onTertiaryFixed = Color(0xFF2A1F00),
    onTertiaryFixedVariant = Color(0xFF4D3B00),
)

/** Colours with a fixed meaning. Outside ColorScheme, so a later wallpaper theme can't change what yellow says. */
@Immutable
data class ClipColors(
    /** Yellow. Only for something that is on this phone or played from it (brief section 3.3). */
    val stored: Color,
    val onStored: Color,
    val storedSupport: Color,
    val workingFill: Color,
    val workingSupport: Color,
    val workingEdge: Color,
    /** Sheets, list groups, the search field, the navigation bar and empty compartments. */
    val raised: Color,
    val snackbarAction: Color,
    val storageAudio: Color,
    val onPicture: Color = Color(0xFFFFFFFF),
    val pictureChip: Color = Color(0xCC101216),
    val pictureButton: Color = Color(0x99101216),
    /** Over the blurred copy behind a portrait picture. */
    val pictureDim: Color = Color(0x66000000),
    /** Behind sheets and dialogs. */
    val scrim: Color = Color(0x66000000),
    /** Behind the save sheet, so the other app stays in view. */
    val saveScrim: Color = Color(0x33000000),
    /** Over the blurred page behind the floating bar. Its words stay readable over any picture (ThemeTest). */
    val bar: Color,
    /** The same bar where Android can't blur. */
    val barSolid: Color,
    val barShadow: Color,
)

val LightClipColors = ClipColors(
    stored = Color(0xFFFFC83D),
    onStored = Color(0xFF2A1F00),
    storedSupport = Color(0xFF4D3B00),
    workingFill = Color(0xFFFFE9AD),
    workingSupport = Color(0xFF4D3B00),
    workingEdge = Color(0xFF6E5000),
    raised = Color(0xFFFFFFFF),
    snackbarAction = Color(0xFF363A43),
    storageAudio = Color(0xFF6E5000),
    bar = Color(0xB8FFFFFF),
    barSolid = Color(0xF5FFFFFF),
    barShadow = Color(0x29101216),
)

val DarkClipColors = ClipColors(
    stored = Color(0xFFFFC83D),
    onStored = Color(0xFF2A1F00),
    storedSupport = Color(0xFF4D3B00),
    workingFill = Color(0xFF4D3D12),
    workingSupport = Color(0xFFD3D7DE),
    workingEdge = Color(0xFFFFC83D),
    raised = Color(0xFF191C22),
    snackbarAction = Color(0xFFD3D7DE),
    storageAudio = Color(0xFF8A6C1A),
    bar = Color(0xB8262A33),
    barSolid = Color(0xF5262A33),
    barShadow = Color(0x66000000),
)

val LocalClipColors = staticCompositionLocalOf { LightClipColors }

val MaterialTheme.clipColors: ClipColors
    @Composable @ReadOnlyComposable get() = LocalClipColors.current
