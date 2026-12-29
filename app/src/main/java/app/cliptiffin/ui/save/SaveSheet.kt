package app.cliptiffin.ui.save

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.Platform
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.InkButton
import app.cliptiffin.ui.components.SheetHandle
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.detailsExpected
import app.cliptiffin.ui.components.detailsPending
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.portrait
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the buttons of S-02 do. [onOpen] and [onWatchAgain] get the clip's id. */
class SaveActions(
    val onRename: (String) -> Unit,
    val onOpen: (Long) -> Unit,
    val onWatchAgain: (Long) -> Unit,
    val onClose: () -> Unit,
)

/**
 * S-02 over the app the link came from. No sheet of Material's: that one opens a second window, which costs
 * time exactly when the owner waits for "Saved". Until the link is stored there is nothing but the scrim.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SaveOverlay(state: SaveUiState, actions: SaveActions, noLinkText: String? = null) {
    val reduced = LocalReducedMotion.current
    val scope = rememberCoroutineScope()
    val shown = remember { Animatable(if (reduced) 1f else 0f) }
    var pulled by remember { mutableFloatStateOf(0f) }
    var height by remember { mutableFloatStateOf(1f) }
    var naming by rememberSaveable { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val close = {
        scope.launch {
            if (!reduced) shown.animateTo(0f, tween(Durations.FADE_OUT))
            actions.onClose()
        }
        Unit
    }

    // Saving takes a few hundredths of a second. Only when it doesn't, the owner sees that something goes on.
    var slow by remember { mutableStateOf(false) }
    if (state == SaveUiState.Saving) LaunchedEffect(Unit) { delay(Durations.SKELETON_AFTER); slow = true }
    val visible = state != SaveUiState.Saving || slow
    LaunchedEffect(visible) { if (visible) shown.animateTo(1f, motion) }
    SavedHaptics(state)
    CloseByItself(state, stopped = naming, onClose = close)
    PredictiveBackHandler { progress ->
        try {
            progress.collect { pulled = it.progress * height * BACK_PULLS }
            close()
        } catch (e: CancellationException) {
            pulled = 0f
            throw e
        }
    }

    val scrim = MaterialTheme.clipColors.scrim.copy(alpha = SCRIM)
    val pane = stringResource(R.string.app_name)
    Box(
        Modifier
            .fillMaxSize()
            .background(scrim)
            .pointerInput(Unit) { detectTapGestures { close() } }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        Alignment.BottomCenter,
    ) {
        if (visible) {
            Surface(
                Modifier
                    .widthIn(max = Sizes.maxContent)
                    .fillMaxWidth()
                    .onSizeChanged { height = it.height.toFloat() }
                    // Only moves the layer: nothing is measured or drawn again while it slides.
                    .graphicsLayer { translationY = (1f - shown.value) * size.height + pulled }
                    .draggable(
                        rememberDraggableState { pulled = (pulled + it).coerceAtLeast(0f) },
                        Orientation.Vertical,
                        onDragStopped = { speed -> if (pulled > height * CLOSES_AT || speed > FAST) close() else pulled = 0f },
                    )
                    // Keeps taps on the sheet from reaching the scrim behind it.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .semantics {
                        paneTitle = pane
                        dismiss { close(); true }
                    },
                shape = Corners.sheet,
                color = MaterialTheme.clipColors.raised,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ) {
                Column(
                    Modifier.windowInsetsPadding(WindowInsets.safeDrawing.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SheetHandle()
                    if (state == SaveUiState.Saving) {
                        LoadingIndicator(Modifier.padding(bottom = Spacing.section).size(Sizes.touchTarget), color = MaterialTheme.colorScheme.primary)
                    } else {
                        SaveContent(state, naming, { naming = it }, SaveActions(actions.onRename, actions.onOpen, actions.onWatchAgain, close), noLinkText = noLinkText)
                    }
                }
            }
        }
    }
}

/** What S-02 says, without the sheet around it, so S-13 can show the same after saving. */
@Composable
fun SaveContent(
    state: SaveUiState,
    naming: Boolean,
    onNaming: (Boolean) -> Unit,
    actions: SaveActions,
    modifier: Modifier = Modifier,
    noLinkText: String? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.sheetEdge, end = Spacing.sheetEdge, bottom = Spacing.large)
            .animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        when (state) {
            SaveUiState.Saving -> Unit
            is SaveUiState.Done -> Saved(state, naming, onNaming, actions)
            is SaveUiState.Rejected -> Refused(state.code, noLinkText, actions.onClose)
        }
    }
}

@Composable
private fun ColumnScope.Saved(state: SaveUiState.Done, naming: Boolean, onNaming: (Boolean) -> Unit, actions: SaveActions) {
    val row = state.clip
    val watched = state.alreadySaved && row.watchState == WatchState.WATCHED
    val headline = stringResource(
        when {
            watched -> R.string.save_already_watched
            state.alreadySaved -> R.string.save_already
            else -> R.string.save_done
        },
    )
    val spoken = if (state.alreadySaved) "$headline. ${clipTitle(row)}" else stringResource(R.string.a11y_saved, clipTitle(row))
    Row(
        Modifier.semantics(mergeDescendants = true) { heading(); liveRegion = LiveRegionMode.Polite; contentDescription = spoken },
        Arrangement.spacedBy(Spacing.item),
        Alignment.CenterVertically,
    ) {
        Tick()
        Text(headline, Modifier.weight(1f).clearAndSetSemantics {}, style = MaterialTheme.typography.titleLarge)
    }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val below = when {
        watched -> null
        state.alreadySaved -> R.string.save_already_body
        state.firstEver -> R.string.save_first_ever
        else -> null
    }
    if (below != null) {
        Text(stringResource(below), Modifier.padding(top = Spacing.small), color = quiet, style = MaterialTheme.typography.bodyMedium)
    }
    var name by rememberSaveable(row.id, stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val save = {
        if (name.text.isNotBlank()) actions.onRename(name.text)
        onNaming(false)
    }
    Row(Modifier.fillMaxWidth().padding(top = 18.dp), Arrangement.spacedBy(Spacing.large), Alignment.CenterVertically) {
        // Most Facebook links are reels, so the empty tile already has the shape the picture will have.
        val tall = if (row.thumbPath == null) row.platform == Platform.FACEBOOK else row.portrait
        ClipPicture(
            remember(row) { row.picture() },
            Modifier.width(80.dp).aspectRatio(if (tall) 4f / 5f else 16f / 9f),
            showDisc = false,
            showPlayed = false,
        )
        if (naming) NameField(name, { name = it }, save, Modifier.weight(1f)) else ClipWords(state, Modifier.weight(1f))
    }
    Column(Modifier.fillMaxWidth().padding(top = 22.dp)) {
        if (naming) {
            InkButton(stringResource(R.string.save_name_button), save, Modifier.align(Alignment.End), enabled = name.text.isNotBlank())
        } else {
            val rename = {
                val now = row.title.orEmpty()
                name = TextFieldValue(now, TextRange(0, now.length))
                onNaming(true)
            }
            val again = stringResource(R.string.save_watch_again)
            val open = stringResource(R.string.action_open)
            SaveButtons(
                renameText = stringResource(if (row.title == null) R.string.action_add_name else R.string.action_rename),
                onRename = rename,
                onDone = actions.onClose,
                mainText = if (watched) again else open,
                onMain = { if (watched) actions.onWatchAgain(row.id) else actions.onOpen(row.id) },
            )
        }
    }
}

@Composable
private fun ClipWords(state: SaveUiState.Done, modifier: Modifier) {
    val row = state.clip
    val reduced = LocalReducedMotion.current
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val small = MaterialTheme.typography.bodyMedium
    // Changes in place when the real title comes.
    AnimatedContent(
        clipTitle(row) to row.author,
        modifier,
        transitionSpec = {
            if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else fadeIn(tween(Durations.DETAILS_ARRIVE)) togetherWith fadeOut(tween(Durations.DETAILS_ARRIVE))
        },
        label = "details",
    ) { (title, author) ->
        Column {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = if (LargeText.stacks) 4 else 2, overflow = TextOverflow.Ellipsis)
            if (author != null) Text(author, Modifier.padding(top = Spacing.inset), color = quiet, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Without a title the words above already name the site.
            if (row.title != null) Text(siteName(row.platform), Modifier.padding(top = if (author == null) Spacing.inset else 0.dp), color = quiet, style = small)
            val news = when {
                row.detailsExpected && state.offline -> R.string.save_offline
                row.detailsPending -> R.string.save_pending
                row.title == null -> R.string.save_no_details
                else -> null
            }
            if (news != null) Text(stringResource(news), Modifier.padding(top = Spacing.inset), color = quiet, style = small)
        }
    }
}

/** The text field takes the place of the title. */
@Composable
private fun NameField(name: TextFieldValue, onName: (TextFieldValue) -> Unit, onSave: () -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    OutlinedTextField(
        name,
        { onName(it.copy(text = it.text.replace('\n', ' ').take(MOST_NAME))) },
        modifier.focusRequester(focus),
        textStyle = MaterialTheme.typography.bodyLarge,
        label = { Text(stringResource(R.string.save_name_label)) },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions { onSave() },
        maxLines = 3,
        shape = MaterialTheme.shapes.large,
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
    )
}

@Composable
private fun SaveButtons(renameText: String, onRename: () -> Unit, onDone: () -> Unit, mainText: String, onMain: () -> Unit) {
    val done = stringResource(R.string.action_done)
    if (LargeText.stacks) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
            TonalButton(mainText, onMain, Modifier.fillMaxWidth())
            PlainButton(done, onDone, Modifier.fillMaxWidth())
            PlainButton(renameText, onRename, Modifier.fillMaxWidth(), R.drawable.ic_edit)
        }
    } else {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // The words of the button line up with the picture above.
            Box(Modifier.weight(1f)) { PlainButton(renameText, onRename, Modifier.offset(x = -Spacing.item), R.drawable.ic_edit) }
            PlainButton(done, onDone)
            TonalButton(mainText, onMain, Modifier.padding(start = Spacing.inset))
        }
    }
}

@Composable
private fun ColumnScope.Refused(code: ErrorCode, noLinkText: String?, onClose: () -> Unit) {
    val couldNotSave = code == ErrorCode.UNKNOWN
    val site = stringResource(R.string.app_name)
    val title = when {
        couldNotSave -> stringResource(R.string.save_failed_title)
        code == ErrorCode.NO_LINK && noLinkText != null -> noLinkText
        else -> errorTitle(code, site)
    }
    val body = when {
        couldNotSave -> stringResource(R.string.save_failed_body)
        code == ErrorCode.NO_LINK && noLinkText != null -> null
        else -> errorBody(code, site)
    }
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Assertive }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(Circle).background(MaterialTheme.colorScheme.surfaceContainerHigh, Corners.full), Alignment.Center) {
                Icon(painterResource(if (couldNotSave) R.drawable.ic_error else R.drawable.ic_link_off), null, Modifier.size(Sizes.iconMedium))
            }
            Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        if (body != null) {
            Text(body, Modifier.padding(top = Spacing.item), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
        }
    }
    TonalButton(stringResource(R.string.action_close), onClose, Modifier.align(Alignment.End).padding(top = 22.dp))
}

/** An ink circle in which the tick is drawn, once. */
@Composable
private fun Tick() {
    val reduced = LocalReducedMotion.current
    var ticked by rememberSaveable { mutableStateOf(reduced) }
    val drawn = remember { Animatable(if (ticked) 1f else 0f) }
    LaunchedEffect(Unit) {
        drawn.animateTo(1f, tween(Durations.CHECK, easing = FastOutSlowInEasing))
        ticked = true
    }
    val ink = MaterialTheme.colorScheme.primary
    val on = MaterialTheme.colorScheme.onPrimary
    val whole = remember { Path() }
    val part = remember { Path() }
    val measure = remember { PathMeasure() }
    Box(
        Modifier.size(Circle).drawBehind {
            drawCircle(ink)
            whole.rewind()
            whole.moveTo(size.width * 0.29f, size.height * 0.52f)
            whole.lineTo(size.width * 0.44f, size.height * 0.67f)
            whole.lineTo(size.width * 0.72f, size.height * 0.37f)
            measure.setPath(whole, false)
            part.rewind()
            measure.getSegment(0f, measure.length * drawn.value, part)
            drawPath(part, on, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        },
    )
}

@Composable
private fun SavedHaptics(state: SaveUiState) {
    val haptics = LocalHapticFeedback.current
    // Once per sheet, not again after the phone was turned.
    var felt by rememberSaveable { mutableStateOf(false) }
    val kind = state::class
    LaunchedEffect(kind) {
        if (felt || state == SaveUiState.Saving) return@LaunchedEffect
        felt = true
        haptics.performHapticFeedback(if (state is SaveUiState.Done) HapticFeedbackType.Confirm else HapticFeedbackType.Reject)
    }
}

/** Closes the sheet after a while. The wait starts again when details arrive, and never when something went wrong. */
@Composable
private fun CloseByItself(state: SaveUiState, stopped: Boolean, onClose: () -> Unit) {
    var stoppedForGood by rememberSaveable { mutableStateOf(false) }
    if (stopped) stoppedForGood = true
    val clip = (state as? SaveUiState.Done)?.clip ?: return
    if (stoppedForGood) return
    val accessibility = LocalAccessibilityManager.current
    val current by rememberUpdatedState(onClose)
    LaunchedEffect(clip.title, clip.thumbPath, clip.metaState) {
        delay(accessibility?.calculateRecommendedTimeoutMillis(OPEN_MS, containsIcons = true, containsText = true, containsControls = true) ?: OPEN_MS)
        current()
    }
}

private val Circle = 32.dp
private const val OPEN_MS = 4_000L
private const val MOST_NAME = 200

/** 20 %: the videos behind stay in view (design brief S-02). */
private const val SCRIM = 0.2f
private const val CLOSES_AT = 0.3f
private const val BACK_PULLS = 0.15f
private const val FAST = 1_500f
