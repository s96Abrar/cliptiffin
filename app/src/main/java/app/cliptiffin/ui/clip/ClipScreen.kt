package app.cliptiffin.ui.clip

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.FinishedCard
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.Notice
import app.cliptiffin.ui.components.NoticeAction
import app.cliptiffin.ui.components.StatusControl
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.detailsPending
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.portrait
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.library.MenuLine
import app.cliptiffin.ui.library.savedLine
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.ErrorAction
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import app.cliptiffin.ui.theme.text
import app.cliptiffin.ui.theme.texts

@Immutable
class ClipActions(
    val onBack: () -> Unit = {},
    val onWatch: () -> Unit = {},
    val onStatus: (WatchState) -> Unit = {},
    val onFinished: (Boolean) -> Unit = {},
    val onRename: () -> Unit = {},
    val onCopyLink: () -> Unit = {},
    val onCheckAgain: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

/**
 * S-03. [known] is the clip as the list showed it: the picture has to be there in the very first frame, or it
 * couldn't grow out of its row. The rest follows a moment later without a spinner.
 */
@Composable
fun ClipScreen(state: ClipUiState, known: ClipRow?, now: Long, actions: ClipActions, modifier: Modifier = Modifier) {
    val ready = state as? ClipUiState.Ready
    val row = ready?.clip?.row ?: known ?: return
    val window = LocalWindowInfo.current.containerDpSize
    if (window.width > window.height) Wide(row, ready, now, actions, modifier) else Tall(row, ready, now, window, actions, modifier)
}

@Composable
private fun Tall(row: ClipRow, ready: ClipUiState.Ready?, now: Long, window: DpSize, actions: ClipActions, modifier: Modifier) {
    StatusBarIcons(light = row.thumbPath != null)
    val height = when {
        row.thumbPath == null -> TILE
        row.portrait -> min(window.height * 0.42f, TALLEST)
        else -> min(window.width * 9f / 16f, TALLEST)
    }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Above the tint, which starts behind the round corners.
            ClipHero(row, watchText(row), actions.onWatch, Corners.heroBottom, Modifier.zIndex(1f).fillMaxWidth().height(height))
            Column(Modifier.fillMaxWidth().tint(row), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier
                        .widthIn(max = Sizes.maxContent)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = Spacing.screenEdge, vertical = Spacing.sheetEdge),
                ) { Details(row, ready, now, actions) }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
        // Stay in reach while the page scrolls under them.
        TopButtons(ready?.clip, actions, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
    }
}

/** A phone on its side, or a tablet: the picture stays, the rest scrolls beside it. */
@Composable
private fun Wide(row: ClipRow, ready: ClipUiState.Ready?, now: Long, actions: ClipActions, modifier: Modifier) {
    Row(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Box(Modifier.weight(0.45f).fillMaxHeight().padding(Spacing.large)) {
            val tall = row.thumbPath != null && row.portrait
            ClipHero(row, watchText(row), actions.onWatch, MaterialTheme.shapes.extraLarge, Modifier.fillMaxWidth().then(if (tall) Modifier.fillMaxHeight() else Modifier.aspectRatio(16f / 9f)))
            TopButtons(ready?.clip, actions, Modifier.padding(Spacing.inset))
        }
        Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = Spacing.small, top = Spacing.sheetEdge, end = Spacing.sheetEdge)) {
            Details(row, ready, now, actions)
            Spacer(Modifier.padding(top = Spacing.section).windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

@Composable
private fun TopButtons(clip: ClipView?, actions: ClipActions, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(Spacing.inset), verticalAlignment = Alignment.CenterVertically) {
        PictureButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), actions.onBack)
        Spacer(Modifier.weight(1f))
        Box {
            var open by remember { mutableStateOf(false) }
            PictureButton(R.drawable.ic_more_vert, stringResource(R.string.a11y_menu), { open = clip != null })
            DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                MenuLine(R.string.action_rename, R.drawable.ic_edit) { open = false; actions.onRename() }
                MenuLine(R.string.action_copy_link, R.drawable.ic_link) { open = false; actions.onCopyLink() }
                if (clip != null && clip.row.metaState == MetaState.FAILED) {
                    MenuLine(R.string.clip_try_details, R.drawable.ic_refresh) { open = false; actions.onCheckAgain() }
                }
                MenuLine(R.string.action_delete_clip, R.drawable.ic_delete, danger = true) { open = false; actions.onDelete() }
            }
        }
    }
}

@Composable
private fun ColumnScope.Details(row: ClipRow, ready: ClipUiState.Ready?, now: Long, actions: ClipActions) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.typography.bodyMedium
    Column(if (LocalReducedMotion.current) Modifier else Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
        Text(clipTitle(row), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (row.author != null) Text(row.author, Modifier.padding(top = Spacing.inset), color = quiet, style = line)
        Text(savedLine(row, now), Modifier.padding(top = if (row.author == null) Spacing.inset else 0.dp), color = quiet, style = line)
        if (row.detailsPending) Text(stringResource(if (ready?.offline == true) R.string.lib_details_offline else R.string.save_pending), color = quiet, style = line)
    }
    Spacer(Modifier.height(Spacing.sheetEdge))
    // Phase 7 puts Play before it, for a clip whose video or audio is stored.
    MainButton(watchText(row), actions.onWatch, icon = R.drawable.ic_open_in_new)
    if (ready == null) return
    val error = ready.clip.metaError
    if (error != null && row.metaState == MetaState.FAILED && error in SHOWN_ERRORS) {
        DetailsNotice(error, siteName(row.platform), actions, Modifier.padding(top = Spacing.large))
    }
    // Phase 6 puts the tiffin box and the Protect row here (Ready.DOWNLOADS).
    Spacer(Modifier.height(Spacing.section))
    if (ready.askFinished) {
        FinishedCard(clipTitle(row), remember(row) { row.picture() }, { actions.onFinished(true) }, { actions.onFinished(false) })
    } else {
        StatusControl(row.watchState, actions.onStatus)
    }
}

/** Only what the owner can do something about. That a title is missing is no reason for a box on the page. */
private val SHOWN_ERRORS = setOf(ErrorCode.LOGIN_REQUIRED, ErrorCode.PRIVATE_OR_REMOVED, ErrorCode.AGE_RESTRICTED, ErrorCode.GEO_BLOCKED)

@Composable
private fun DetailsNotice(error: ErrorCode, site: String, actions: ClipActions, modifier: Modifier) {
    val buttons = error.texts().actions.mapNotNull { action ->
        val does = when (action) {
            ErrorAction.CHECK_AGAIN -> actions.onCheckAgain
            ErrorAction.CHECK_IN_SITE -> actions.onWatch
            ErrorAction.DELETE_CLIP -> actions.onDelete
            else -> null
        }
        does?.let { NoticeAction(action.text(site), onClick = it) }
    }
    Notice(errorTitle(error, site), errorBody(error, site), buttons, modifier)
}

@Composable
private fun watchText(row: ClipRow) = stringResource(R.string.action_watch_in, siteName(row.platform))

/** The picture's own colour, very light, fading into the page. */
private fun Modifier.tint(row: ClipRow): Modifier {
    val color = Color(row.averageColor ?: return this).copy(alpha = 0.12f)
    return drawBehind {
        val up = BEHIND_CORNERS.toPx()
        val fade = TINT.toPx()
        drawRect(Brush.verticalGradient(listOf(color, Color.Transparent), -up, fade - up), Offset(0f, -up), Size(size.width, fade))
    }
}

/** White icons over the shaded picture; the page below never reaches the status bar. */
@Composable
private fun StatusBarIcons(light: Boolean) {
    val window = LocalActivity.current?.window ?: return
    val dark = isSystemInDarkTheme()
    DisposableEffect(window, dark, light) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = !dark && !light
        onDispose { bars.isAppearanceLightStatusBars = !dark }
    }
}

/** For one clip or several. Says what goes and how much that frees; there is no other choice (rule 13). */
@Composable
fun DeleteDialog(question: DeleteQuestion, size: String, onAnswer: (Boolean) -> Unit) {
    val amount = question.clipIds.size
    val one = amount == 1
    val body = stringResource(if (one) R.string.dlg_delete_clip_body else R.string.dlg_delete_n_body, size)
    ConfirmDialog(
        title = if (one) stringResource(R.string.dlg_delete_clip_title) else pluralStringResource(R.plurals.dlg_delete_n_title, amount, amount),
        body = if (question.anyProtected) "$body ${stringResource(R.string.dlg_delete_protected)}" else body,
        confirm = stringResource(if (one) R.string.dlg_delete_clip_button else R.string.dlg_delete_n_button),
        onConfirm = { onAnswer(true) },
        onCancel = { onAnswer(false) },
        danger = true,
    )
}

private val TILE = 232.dp
private val TALLEST = 400.dp
private val TINT = 160.dp
private val BEHIND_CORNERS = 28.dp
