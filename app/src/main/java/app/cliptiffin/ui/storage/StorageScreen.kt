package app.cliptiffin.ui.storage

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.CleanupRule
import app.cliptiffin.core.MediaKind
import app.cliptiffin.data.StoredFileRow
import app.cliptiffin.files.StorageUsage
import app.cliptiffin.ui.clip.fileSize
import app.cliptiffin.ui.components.BackBar
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.FullLine
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.GroupSwitch
import app.cliptiffin.ui.components.Notice
import app.cliptiffin.ui.components.NoticeAction
import app.cliptiffin.ui.components.PictureUi
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.RemoveButton
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.rowColumns
import app.cliptiffin.ui.components.rowGap
import app.cliptiffin.ui.components.rowsSideBySide
import app.cliptiffin.ui.components.rowsWidth
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.components.statusText
import app.cliptiffin.ui.library.MenuLine
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import kotlinx.coroutines.delay

/** What S-14 does. The ViewModel's functions are passed in by the root. */
@androidx.compose.runtime.Immutable
class StorageActions(
    val onBack: () -> Unit = {},
    val onOpen: (clipId: Long) -> Unit = {},
    val onRemove: (StoredFileRow) -> Unit = {},
    val onProtect: (StoredFileRow, Boolean) -> Unit = { _, _ -> },
    val onRemoveWatched: () -> Unit = {},
    val onTryAgain: () -> Unit = {},
    val onAutomatic: (Boolean) -> Unit = {},
)

/** S-14. Everything in one lazy grid: one column on a phone, two or more on a wide window. */
@Composable
fun StorageScreen(state: StorageUiState, actions: StorageActions, modifier: Modifier = Modifier) {
    var late by remember { mutableStateOf(false) }
    // While the files are read: six grey rows, after a short wait, so a quick answer shows none.
    LaunchedEffect(Unit) {
        delay(LOADING_WAIT_MS)
        late = true
    }
    var askBulk by rememberSaveable { mutableStateOf(false) }
    // The id of a protected file whose removal waits for the owner's answer.
    var askProtected by rememberSaveable { mutableStateOf<Long?>(null) }
    val wide = rowsSideBySide()
    val files = state.files
    val usage = state.usage

    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = rowColumns(wide),
            modifier = Modifier.rowsWidth(wide),
            contentPadding = PaddingValues(start = Spacing.screenEdge, end = Spacing.screenEdge, bottom = Spacing.listEnd),
            verticalArrangement = Arrangement.spacedBy(rowGap(wide)),
            horizontalArrangement = Arrangement.spacedBy(rowGap(wide)),
        ) {
            item(span = FullLine) { BackBar(actions.onBack) }
            // Nothing stored: no figure. One that is a moment behind the list would name a size that isn't there.
            item(span = FullLine) { Total(usage, showSize = files?.isEmpty() != true) }
            if (files == null) {
                if (usage != null) item(span = FullLine) { Figures(usage, state.textBytes) }
                if (late) items(LOADING_ROWS) { LoadingRow() }
            } else if (files.isEmpty()) {
                item(span = FullLine) { EmptyState(stringResource(R.string.store_empty_title), body = stringResource(R.string.store_empty_body), edge = 0.dp) }
                if (state.textBytes > 0) item(span = FullLine) { TextFigure(state.textBytes, Modifier.padding(top = Spacing.item)) }
                // Nothing is stored, but the rule may still be on: the switch stays, so that it can be switched off.
                if (state.rule != CleanupRule.OFF) automatic(state.rule, actions.onAutomatic)
            } else {
                if (usage != null) item(span = FullLine) { Figures(usage, state.textBytes) }
                state.failed?.let { code ->
                    item(span = FullLine) {
                        Notice(
                            errorTitle(code, ""), errorBody(code, ""),
                            listOf(NoticeAction(stringResource(R.string.action_try_again), onClick = actions.onTryAgain)),
                            Modifier.padding(top = Spacing.item),
                        )
                    }
                }
                if (state.watchedFiles > 0) {
                    item(span = FullLine) {
                        RemoveButton(
                            text = pluralStringResource(R.plurals.store_bulk, state.watchedClips, state.watchedClips),
                            support = stringResource(R.string.store_bulk_frees, fileSize(state.watchedBytes)),
                            onClick = { askBulk = true },
                            modifier = Modifier.padding(top = Spacing.item),
                        )
                    }
                }
                automatic(state.rule, actions.onAutomatic)
                item(span = FullLine) { GroupHeading(stringResource(R.string.store_largest)) }
                itemsIndexed(files, key = { _, row -> row.mediaId }) { index, row ->
                    FileItem(row, if (wide) 0 else index, if (wide) 1 else files.size, actions) { askProtected = it.mediaId }
                }
            }
        }
    }

    if (askBulk) {
        ConfirmDialog(
            title = pluralStringResource(R.plurals.dlg_bulk_title, state.watchedFiles, state.watchedFiles),
            body = stringResource(R.string.dlg_bulk_body, fileSize(state.watchedBytes)),
            confirm = stringResource(R.string.dlg_bulk_button),
            onConfirm = { askBulk = false; actions.onRemoveWatched() },
            onCancel = { askBulk = false },
            danger = true,
        )
    }
    askProtected?.let { id ->
        files?.firstOrNull { it.mediaId == id }?.let { row ->
            ProtectedDialog(
                size = fileSize(row.sizeBytes),
                onRemove = { askProtected = null; actions.onRemove(row) },
                onCancel = { askProtected = null },
            )
        }
    }
}

/** The 7-day switch. Shown with files, and with none while it is on. */
private fun LazyGridScope.automatic(rule: CleanupRule, onChange: (Boolean) -> Unit) {
    item(span = FullLine) {
        GroupSwitch(
            title = stringResource(R.string.store_auto),
            checked = rule == CleanupRule.DAYS_7,
            onChange = onChange,
            index = 0,
            count = 1,
            modifier = Modifier.padding(top = Spacing.betweenGroups),
            support = stringResource(R.string.store_auto_body),
        )
    }
}

/** Asks before a protected file is removed. Only the red button removes it. */
@Composable
internal fun ProtectedDialog(size: String, onRemove: () -> Unit, onCancel: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.dlg_protected_title),
        body = stringResource(R.string.dlg_protected_body, size),
        confirm = stringResource(R.string.dlg_protected_button),
        onConfirm = onRemove,
        onCancel = onCancel,
        danger = true,
    )
}

/** `dlg_auto_*`: "Remove them too" (true), "Only from now on" (false); closing the dialog gives null. */
@Composable
fun CleanupQuestionDialog(question: CleanupQuestion, onAnswer: (Boolean?) -> Unit) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { onAnswer(null) },
        confirmButton = {
            // Two buttons of one width, one under the other.
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                PlainButton(stringResource(R.string.dlg_auto_all), { onAnswer(true) }, Modifier.fillMaxWidth())
                PlainButton(stringResource(R.string.dlg_auto_new), { onAnswer(false) }, Modifier.fillMaxWidth())
            }
        },
        title = { Text(stringResource(R.string.dlg_auto_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                pluralStringResource(R.plurals.dlg_auto_body, question.files, question.files, fileSize(question.bytes)),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surfaceContainerHigh,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
    )
}

/** One file: its picture, its clip's title, and the line with size, kind and status. The whole row opens the clip. */
@Composable
private fun FileItem(row: StoredFileRow, index: Int, count: Int, actions: StorageActions, onAskProtected: (StoredFileRow) -> Unit) {
    GroupItem(
        title = row.clipTitle ?: siteName(row.platform),
        index = index,
        count = count,
        oneLine = true,
        onClick = { actions.onOpen(row.clipId) },
        leading = {
            ClipPicture(
                PictureUi(row.thumbPath, row.platform, portrait = false, averageColor = null, durationMs = null, playable = false),
                Modifier.size(Sizes.listPicture),
                shape = MaterialTheme.shapes.small,
                showLength = false,
                showDisc = false,
                showSite = LocalDensity.current.fontScale <= NAME_FITS,
            )
        },
        below = { FileLine(row) },
        endButton = { FileMenu(row, actions, onAskProtected) },
    )
}

@Composable
private fun FileLine(row: StoredFileRow) {
    val locale = LocalLocale.current.platformLocale
    val kind = stringResource(if (row.kind == MediaKind.VIDEO) R.string.kind_video else R.string.kind_audio).lowercase(locale)
    val status = stringResource(statusText(row.watchState)).lowercase(locale)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (row.isProtected) {
            Icon(
                painterResource(R.drawable.ic_lock_filled),
                stringResource(R.string.snack_protected),
                Modifier.size(SMALL_ICON).padding(end = 4.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            stringResource(R.string.store_row, fileSize(row.sizeBytes), kind, status),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FileMenu(row: StoredFileRow, actions: StorageActions, onAskProtected: (StoredFileRow) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        ClipIconButton(R.drawable.ic_more_vert, stringResource(R.string.a11y_menu), { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = MaterialTheme.shapes.large,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            MenuLine(if (row.isProtected) R.string.action_unprotect else R.string.action_protect, R.drawable.ic_lock) {
                open = false
                actions.onProtect(row, !row.isProtected)
            }
            MenuLine(R.string.action_remove_file, R.drawable.ic_delete, danger = true) {
                open = false
                if (row.isProtected) onAskProtected(row) else actions.onRemove(row)
            }
            MenuLine(R.string.action_open_clip, R.drawable.ic_open_in_new) {
                open = false
                actions.onOpen(row.clipId)
            }
        }
    }
}


/** The heading and the size of the video and audio together. Empty but as tall while the size is not known. */
@Composable
private fun Total(usage: StorageUsage?, showSize: Boolean) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.item)) {
        ScreenTitle(stringResource(R.string.store_title))
        if (showSize) Text(
            usage?.let { fileSize(it.videoBytes + it.audioBytes) } ?: " ",
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** The bar of video, audio and free space, then the three figures in words. */
@Composable
private fun Figures(usage: StorageUsage, textBytes: Long) {
    val colors = MaterialTheme.clipColors
    val free = MaterialTheme.colorScheme.surfaceContainerHighest
    val video = usage.videoBytes
    val audio = usage.audioBytes
    val total = (video + audio + usage.freeBytes).coerceAtLeast(1L)
    Column(Modifier.fillMaxWidth().padding(top = Spacing.item), verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(BAR_HEIGHT).clip(Corners.full).clearAndSetSemantics {}) {
            val parts = listOf(video to colors.stored, audio to colors.storageAudio, usage.freeBytes to free).filter { it.first > 0 }
            val room = maxWidth - PART_GAP * (parts.size - 1).coerceAtLeast(0)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(PART_GAP)) {
                parts.forEach { (bytes, color) ->
                    Box(Modifier.width(maxOf(MIN_PART, room * (bytes.toFloat() / total))).fillMaxHeight().background(color))
                }
            }
        }
        // A figure for a kind that is not stored would only say "0 B": the line is left out.
        if (video > 0) Figure(colors.stored, stringResource(R.string.store_video, fileSize(video)))
        if (audio > 0) Figure(colors.storageAudio, stringResource(R.string.store_audio, fileSize(audio)))
        TextFigure(textBytes)
        Text(stringResource(R.string.store_free, fileSize(usage.freeBytes)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The texts, far too small for a part of the bar, so without a dot. */
@Composable
private fun TextFigure(bytes: Long, modifier: Modifier = Modifier) {
    if (bytes > 0) Text(
        stringResource(R.string.store_text, fileSize(bytes)), modifier,
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A figure of the bar, with a dot of its colour. The dot says nothing to TalkBack: the words say it all. */
@Composable
private fun Figure(color: Color, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(DOT).clip(Corners.full).background(color))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LoadingRow() {
    Box(Modifier.fillMaxWidth().height(Sizes.listItem).clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

private val BAR_HEIGHT = 12.dp
private val PART_GAP = 2.dp
private val MIN_PART = 4.dp
private val DOT = 8.dp

/** Above this text size the site's name doesn't fit under its icon in a picture 56 dp wide. */
private const val NAME_FITS = 1.3f
private val SMALL_ICON = 16.dp
private const val LOADING_ROWS = 6
private const val LOADING_WAIT_MS = 300L
