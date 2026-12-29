package app.cliptiffin.ui.player

import android.content.Context
import android.view.Window
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.state.rememberPlayPauseButtonState
import androidx.media3.ui.compose.state.rememberPlaybackSpeedState
import androidx.media3.ui.compose.state.rememberProgressStateWithTickInterval
import androidx.media3.ui.compose.state.rememberSeekBackButtonState
import androidx.media3.ui.compose.state.rememberSeekForwardButtonState
import app.cliptiffin.R
import app.cliptiffin.data.ClipRow
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.clockText
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.components.spokenTime
import app.cliptiffin.ui.theme.ClipTiffinTheme
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import java.text.NumberFormat
import kotlinx.coroutines.delay

@Immutable
class PlayerActions(
    val onClose: () -> Unit = {},
    val onSpeed: (Float) -> Unit = {},
    val onGetAgain: () -> Unit = {},
    val onWatchOutside: () -> Unit = {},
    /** Opens the text at this time. Null while there is no text screen. */
    val onText: ((Long) -> Unit)? = null,
)

/**
 * S-07. Always dark, on black, without the phone's bars. The picture and what the buttons do come from Media3's own Compose
 * parts; how they look is the brief's. [player] is null for the moments in which nothing can play.
 */
@Composable
fun PlayerScreen(state: PlayerUiState, player: Player?, actions: PlayerActions, modifier: Modifier = Modifier) {
    ClipTiffinTheme(darkTheme = true, reducedMotion = LocalReducedMotion.current) {
        HiddenBars()
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Box(modifier.fillMaxSize().background(Color.Black)) {
                when (state) {
                    PlayerUiState.Loading, PlayerUiState.Gone -> Waiting(Modifier.align(Alignment.Center))
                    is PlayerUiState.FileGone -> Problem(state.row, R.string.player_gone, actions, outside = false)
                    is PlayerUiState.CantPlay -> Problem(state.row, R.string.player_cant_play, actions, outside = true)
                    is PlayerUiState.Ready -> if (player != null) Playing(state, player, actions)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Playing(state: PlayerUiState.Ready, player: Player, actions: PlayerActions) {
    val playPause = rememberPlayPauseButtonState(player)
    val paused = playPause.showPlay
    KeepScreenOn(!paused)
    if (!state.isVideo) {
        // Nothing to look at that the controls could cover, so they stay.
        Column(Modifier.fillMaxSize().keepClear(), horizontalAlignment = Alignment.CenterHorizontally) {
            TopLine(state.row, actions.onClose)
            Box(Modifier.weight(1f).fillMaxWidth().padding(Spacing.screenEdge), Alignment.Center) {
                ClipPicture(
                    remember(state.row) { state.row.picture() },
                    Modifier.widthIn(max = Sizes.maxContent).aspectRatio(16f / 9f),
                    MaterialTheme.shapes.extraLarge, landscapeFrame = true, showLength = false, showDisc = false, showPlayed = false,
                )
            }
            MiddleButtons(player, paused, playPause::onClick)
            BottomLines(state, player, actions, onBusy = {}, onUse = {})
        }
        return
    }

    val phone = LocalAccessibilityManager.current
    val talkBack = talkBackIsOn()
    var visible by rememberSaveable { mutableStateOf(true) }
    // The menu is open, or a finger is on the slider.
    var busy by remember { mutableStateOf(false) }
    var used by remember { mutableIntStateOf(0) }
    val stay = paused || talkBack || busy
    LaunchedEffect(stay, visible, used) {
        if (stay) {
            visible = true
        } else if (visible) {
            delay(phone?.calculateRecommendedTimeoutMillis(Durations.CONTROLS_HIDE_AFTER, containsIcons = true, containsControls = true) ?: Durations.CONTROLS_HIDE_AFTER)
            visible = false
        }
    }
    // A plain gesture, not a button: TalkBack never needs it, because for TalkBack the controls stay.
    val tap by rememberUpdatedState { visible = !visible || stay }
    ContentFrame(player, Modifier.fillMaxSize().pointerInput(player) { detectTapGestures { tap() } }, contentScale = ContentScale.Fit)
    val reduced = LocalReducedMotion.current
    AnimatedVisibility(
        visible,
        enter = fadeIn(tween(if (reduced) 0 else Durations.CONTROLS_IN)),
        exit = fadeOut(tween(if (reduced) 0 else Durations.CONTROLS_OUT)),
    ) {
        // Dark enough for white words on a white picture. A tap beside a button still reaches the picture below.
        Column(Modifier.fillMaxSize().background(MaterialTheme.clipColors.pictureTrack).keepClear(), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
            TopLine(state.row, actions.onClose)
            MiddleButtons(player, paused) { used++; playPause.onClick() }
            BottomLines(state, player, actions, onBusy = { busy = it }, onUse = { used++ })
        }
    }
}

@Composable
private fun TopLine(row: ClipRow, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(Spacing.inset), Arrangement.spacedBy(Spacing.small), Alignment.CenterVertically) {
        ClipIconButton(R.drawable.ic_close, stringResource(R.string.action_close), onClose)
        Text(
            clipTitle(row), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            maxLines = if (LargeText.stacks) 3 else 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** In this order also where people read from right to left: it is the direction of time in every player. */
@OptIn(UnstableApi::class)
@Composable
private fun MiddleButtons(player: Player, paused: Boolean, onPlayPause: () -> Unit) = LeftToRight {
    val back = rememberSeekBackButtonState(player)
    val forward = rememberSeekForwardButtonState(player)
    val clip = MaterialTheme.clipColors
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.section), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_replay_10, stringResource(R.string.a11y_back10), Sizes.playerSkip, Color.Transparent, Color.White, back::onClick)
        RoundButton(
            if (paused) R.drawable.ic_play_arrow_filled else R.drawable.ic_pause_filled, stringResource(if (paused) R.string.action_play else R.string.a11y_pause),
            Sizes.playerButton, clip.stored, clip.onStored, onPlayPause,
        )
        RoundButton(R.drawable.ic_forward_10, stringResource(R.string.a11y_forward10), Sizes.playerSkip, Color.Transparent, Color.White, forward::onClick)
    }
}

@Composable
private fun RoundButton(icon: Int, description: String, size: Dp, container: Color, content: Color, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(Corners.full).background(container).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }, Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.playerIcon), tint = content)
    }
}

/** The slider, the times, the speed and the text. [onBusy]: hide nothing now. [onUse]: count the three seconds again. */
@OptIn(UnstableApi::class)
@Composable
private fun BottomLines(state: PlayerUiState.Ready, player: Player, actions: PlayerActions, onBusy: (Boolean) -> Unit, onUse: () -> Unit) = LeftToRight {
    val progress = rememberProgressStateWithTickInterval(player, PlayerViewModel.TICK_MS)
    // Until the file is read the player doesn't know its length, but the site told us.
    val length = progress.durationMs.takeIf { it > 0 } ?: state.row.durationMs ?: 0
    var dragged by remember { mutableStateOf(false) }
    var finger by remember { mutableFloatStateOf(0f) }
    val at = if (dragged) finger.toLong() else progress.currentPositionMs.coerceIn(0, length.coerceAtLeast(0))
    Column(Modifier.widthIn(max = Sizes.maxContent).fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.small)) {
        val resources = LocalResources.current
        val spoken = stringResource(R.string.a11y_position, spokenTime(resources, at), spokenTime(resources, length))
        val stored = MaterialTheme.clipColors.stored
        Slider(
            value = at.toFloat(),
            onValueChange = { finger = it; dragged = true; onBusy(true) },
            onValueChangeFinished = { player.seekTo(finger.toLong()); dragged = false; onBusy(false); onUse() },
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = spoken },
            enabled = length > 0,
            valueRange = 0f..length.coerceAtLeast(1).toFloat(),
            colors = SliderDefaults.colors(thumbColor = stored, activeTrackColor = stored, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
        )
        // Wraps at 200 % text instead of squeezing the times.
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            // The slider says the same in words.
            Row(Modifier.clearAndSetSemantics {}, Arrangement.spacedBy(Spacing.item)) {
                Text(clockText(at), style = MaterialTheme.typography.labelLarge)
                Text(clockText(length), color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.labelLarge)
            }
            Row {
                Speed(player, actions.onSpeed, onBusy)
                if (state.hasTranscript && actions.onText != null) {
                    PlainButton(stringResource(R.string.kind_text), { actions.onText.invoke(player.currentPosition) }, icon = R.drawable.ic_notes)
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun Speed(player: Player, onSpeed: (Float) -> Unit, onBusy: (Boolean) -> Unit) {
    val now = rememberPlaybackSpeedState(player).playbackSpeed
    var open by remember { mutableStateOf(false) }
    val title = stringResource(R.string.player_speed_title)
    val value = speedText(now)
    fun show(on: Boolean) { open = on; onBusy(on) }
    Box {
        PlainButton(value, { show(true) }, Modifier.semantics { contentDescription = title; stateDescription = value }, icon = R.drawable.ic_speed)
        DropdownMenu(open, { show(false) }, shape = MaterialTheme.shapes.large, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
            SPEEDS.forEach { speed ->
                DropdownMenuItem(
                    { Text(speedText(speed), style = MaterialTheme.typography.bodyLarge) },
                    { show(false); onSpeed(speed) },
                    Modifier.semantics { selected = speed == now },
                    trailingIcon = { if (speed == now) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(Sizes.icon)) },
                )
            }
        }
    }
}

@Composable
private fun speedText(speed: Float): String {
    val locale = LocalLocale.current.platformLocale
    return stringResource(R.string.player_speed_value, remember(speed, locale) { NumberFormat.getInstance(locale).format(speed.toDouble()) })
}

/** The file can't be played. The clip itself is fine, so there is always a way on. */
@Composable
private fun Problem(row: ClipRow, words: Int, actions: PlayerActions, outside: Boolean) {
    Column(Modifier.fillMaxSize().keepClear()) {
        TopLine(row, actions.onClose)
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
            Column(
                Modifier.widthIn(max = Sizes.maxContent).verticalScroll(rememberScrollState()).padding(Spacing.section),
                Arrangement.spacedBy(Spacing.small), Alignment.CenterHorizontally,
            ) {
                Text(
                    stringResource(words), Modifier.padding(bottom = Spacing.large).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
                )
                MainButton(stringResource(R.string.player_get_again), actions.onGetAgain, icon = R.drawable.ic_download)
                if (outside) TonalButton(stringResource(R.string.action_watch_in, siteName(row.platform)), actions.onWatchOutside, Modifier.fillMaxWidth(), icon = R.drawable.ic_open_in_new, large = true)
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Waiting(modifier: Modifier) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(Durations.SKELETON_AFTER); late = true }
    if (late) LoadingIndicator(modifier, color = Color.White)
}

/** Room for the camera and for the phone's bars, also while those are hidden: nothing jumps when a swipe brings them back. */
@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Modifier.keepClear() = windowInsetsPadding(WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout))

@Composable
private fun LeftToRight(content: @Composable () -> Unit) = CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

/** A swipe from the edge brings them back for a moment. */
@Composable
private fun HiddenBars() {
    val window: Window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.systemBarsBehavior
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            bars.systemBarsBehavior = before
        }
    }
}

@Composable
private fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Follows the phone's setting while the player is open. */
@Composable
private fun talkBackIsOn(): Boolean {
    val context: Context = LocalContext.current
    val manager = remember(context) { context.getSystemService(AccessibilityManager::class.java) }
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
