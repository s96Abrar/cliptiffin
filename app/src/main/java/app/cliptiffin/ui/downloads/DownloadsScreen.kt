package app.cliptiffin.ui.downloads

import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobStage
import app.cliptiffin.core.JobType
import app.cliptiffin.core.VideoQuality
import app.cliptiffin.data.SettingsRepository
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.ui.clip.clockTime
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.ClipProgress
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.FullLine
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.LiveText
import app.cliptiffin.ui.components.PictureUi
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.SmallTonalButton
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.components.kindName
import app.cliptiffin.ui.components.rememberPercentText
import app.cliptiffin.ui.components.rowColumns
import app.cliptiffin.ui.components.rowGap
import app.cliptiffin.ui.components.rowsSideBySide
import app.cliptiffin.ui.components.rowsWidth
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.ErrorAction
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import app.cliptiffin.ui.theme.jobActions
import app.cliptiffin.ui.theme.text
import java.io.IOException
import kotlinx.coroutines.flow.first

/**
 * What the downloads page does. Ids: a job's for the job, a clip's for the clip. Immutable, so a new state
 * doesn't make a new one.
 */
@Immutable
class DownloadsActions(
    val onOpen: (clipId: Long) -> Unit = {},
    /** S-05 for the clip of a row that needs a quality. */
    val onQuality: (clipId: Long) -> Unit = {},
    val onCancel: (jobId: Long) -> Unit = {},
    val onDismiss: (jobId: Long) -> Unit = {},
    val onMobileData: (jobId: Long) -> Unit = {},
    val onTry: (jobId: Long) -> Unit = {},
    val onCheckNow: () -> Unit = {},
    val onCopyDetails: (jobId: Long) -> Unit = {},
    val onNotificationSettings: () -> Unit = {},
    val onCloseHint: () -> Unit = {},
    /** S-12 for the clip of a text row: "Finish setup" and "Check code". */
    val onTextHelp: (clipId: Long) -> Unit = {},
    /** S-12, step B: "Paste text". */
    val onAddText: (clipId: Long) -> Unit = {},
    /** S-14, from "Free up space" of a row that failed for lack of space. */
    val onFreeSpace: () -> Unit = {},
)

/**
 * S-06. [state] has no groups until the first list is there: then nothing is drawn. [progress] gives the percentage of a
 * job, and is read only while drawing. [details] has the jobs that have details to copy.
 */
@Composable
fun DownloadsScreen(
    state: DownloadsUiState,
    progress: (Long) -> Int?,
    details: Map<Long, String>,
    checking: Boolean,
    mayNotify: Boolean,
    actions: DownloadsActions,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val groups = state.groups ?: return
    val wide = rowsSideBySide()
    // Lazy: a long queue composes only what is on the screen. On a wide window the rows of a group share the line.
    Box(modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = rowColumns(wide),
            modifier = Modifier.rowsWidth(wide),
            contentPadding = PaddingValues(horizontal = Spacing.screenEdge),
            verticalArrangement = if (wide) Arrangement.spacedBy(rowGap(true)) else Arrangement.Top,
            horizontalArrangement = Arrangement.spacedBy(rowGap(wide)),
        ) {
            item(span = FullLine) { ScreenTitle(stringResource(R.string.nav_downloads), Modifier.padding(start = Spacing.inset, top = Spacing.item)) }
            if (!mayNotify && !state.hintClosed) item(span = FullLine) { NotificationHint(actions) }
            if (groups.isEmpty()) item(span = FullLine) { EmptyState(stringResource(R.string.dl_empty_title), body = stringResource(R.string.dl_empty_body)) }
            groups.forEach { (group, rows) ->
                item(key = group, span = FullLine) { GroupHeading(stringResource(group.heading)) }
                itemsIndexed(rows, key = { _, row -> row.item.jobId }) { index, row ->
                    // Wide: each row is a card of its own, with four round corners; the grid spaces the cards.
                    if (wide) {
                        JobRow(group, row, 0, 1, progress, details, checking, actions, Modifier)
                    } else {
                        JobRow(group, row, index, rows.size, progress, details, checking, actions, Modifier.padding(top = if (index == 0) 0.dp else Sizes.choiceGap))
                    }
                }
            }
            item(span = FullLine) { Spacer(Modifier.padding(top = Spacing.listEnd).windowInsetsBottomHeight(WindowInsets.navigationBars)) }
        }
    }
}

/**
 * Android's question about notifications comes once, at the first download (brief section 8.8). [ask] shows Android's own
 * dialog. The flag is set first, so a question that is cut short by a restart isn't asked again. Nothing waits for the answer.
 */
suspend fun askForNotifications(settings: SettingsRepository, granted: Boolean, ask: () -> Unit) {
    if (granted || settings.settings.first().notificationsAsked) return
    try {
        settings.update { it.copy(notificationsAsked = true) }
    } catch (_: IOException) {
        return                                                          // a full phone: asked at the next start
    }
    ask()
}

private val DownloadGroup.heading: Int
    get() = when (this) {
        DownloadGroup.NOW -> R.string.dl_now
        DownloadGroup.NEXT -> R.string.dl_next
        DownloadGroup.NEEDS_YOU -> R.string.dl_needs_you
        DownloadGroup.DONE_TODAY -> R.string.dl_done_today
    }

/** Notifications are off: one card to say so, and to close it. It is shown until closed. With large text "Settings" goes below. */
@Composable
private fun NotificationHint(actions: DownloadsActions) {
    val stacked = LargeText.stacks
    val settings = @Composable { modifier: Modifier -> SmallTonalButton(stringResource(R.string.dl_notif_settings), actions.onNotificationSettings, modifier) }
    Column(
        Modifier.fillMaxWidth().padding(top = Spacing.item)
            .background(MaterialTheme.clipColors.raised, MaterialTheme.shapes.largeIncreased)
            .padding(start = Spacing.large, top = Spacing.small, bottom = Spacing.small, end = Spacing.inset),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.dl_notif_off), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!stacked) settings(Modifier.padding(start = Spacing.small))
            ClipIconButton(R.drawable.ic_close, stringResource(R.string.action_close), actions.onCloseHint)
        }
        if (stacked) settings(Modifier)
    }
}

/**
 * One job, a card in its group. The picture and the words open the clip (S-03); the button at the end stops a job
 * that isn't over, and takes a failed one off the list. A download's percentage is drawn by [LiveText] and [ClipProgress]: nothing is composed again for it.
 */
@Composable
private fun JobRow(
    group: DownloadGroup, row: DownloadRow, index: Int, count: Int, progress: (Long) -> Int?, details: Map<Long, String>,
    checking: Boolean, actions: DownloadsActions, modifier: Modifier,
) {
    val item = row.item
    val context = LocalContext.current
    val kind = kindName(item.type)
    val site = siteName(item.platform)
    val title = item.clipTitle.ifBlank { site }
    val picture = remember(item.thumbPath, item.platform) { PictureUi(item.thumbPath, item.platform, false, null, null, false) }
    val showSite = LocalDensity.current.fontScale <= LargeTextScale
    val cancellable = group == DownloadGroup.NOW || (group == DownloadGroup.NEXT && !waitsForUpdate(item))
    GroupItem(
        title = title,
        index = index,
        count = count,
        modifier = modifier,
        oneLine = true,
        onClick = { actions.onOpen(item.clipId) },
        leading = { ClipPicture(picture, Modifier.size(Sizes.listPicture), shape = Corners.row, showLength = false, showDisc = false, showSite = showSite) },
        endButton = when {
            cancellable -> {
                { ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_cancel_job, kind), { actions.onCancel(item.jobId) }) }
            }
            group == DownloadGroup.NEEDS_YOU -> {
                { ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_dismiss_job, title), { actions.onDismiss(item.jobId) }) }
            }
            else -> null
        },
    ) {
        when (group) {
            DownloadGroup.NOW -> {
                WorkingLine(item, kind, progress)
                ClipProgress({ progress(item.jobId) }, Modifier.padding(top = Spacing.small))
                if (row.isSlow) SlowLine(site)
            }
            DownloadGroup.NEXT -> {
                val line = when {
                    waitsForUpdate(item) -> stringResource(R.string.dl_waiting_update, kind)
                    row.waitingFor == WaitingFor.WIFI -> stringResource(R.string.dl_waiting_wifi, kind)
                    row.waitingFor == WaitingFor.INTERNET -> stringResource(R.string.dl_waiting_internet, kind)
                    else -> stringResource(R.string.dl_waiting_turn, kind)
                }
                StatusLine(line)
                if (row.isSlow) SlowLine(site)
                if (waitsForUpdate(item)) {
                    SmallTonalButton(stringResource(R.string.action_check_now), actions.onCheckNow, Modifier.padding(top = Spacing.small), enabled = !checking)
                } else if (row.waitingFor == WaitingFor.WIFI) {
                    SmallTonalButton(stringResource(R.string.action_use_mobile_data), { actions.onMobileData(item.jobId) }, Modifier.padding(top = Spacing.small))
                }
            }
            DownloadGroup.NEEDS_YOU -> {
                val error = item.error
                if (error != null) {
                    val time = clockTime(context, error.retryAtMs)
                    Text(errorTitle(error.code, site), Modifier.padding(top = Spacing.inset), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    errorBody(error.code, site, time, error.bytesNeeded?.let { Formatter.formatShortFileSize(context, it) })?.let { StatusLine(it) }
                    RowAction(error.code, item, row, details, checking, actions, site)
                }
            }
            DownloadGroup.DONE_TODAY -> StatusLine(doneLine(row, kind))
        }
    }
}

/** "Video, 62%". TalkBack gets words, and new ones only at 25, 50, 75 percent and the end (brief section 11.1). */
@Composable
private fun WorkingLine(item: DownloadItem, kind: String, progress: (Long) -> Int?) {
    val starting = stringResource(if (item.stage == JobStage.FINISHING) R.string.slot_finishing else R.string.slot_starting)
    val percent = rememberPercentText()
    // The line is formatted here; only the percentage is put in while drawing.
    val startingLine = stringResource(R.string.dl_line_working, kind, starting)
    val percentLine = stringResource(R.string.dl_line_working, kind, PercentSlot)
    val current by rememberUpdatedState(progress)
    val step by remember(item.jobId) { derivedStateOf { current(item.jobId)?.let { it / 25 * 25 } } }
    val spoken = step?.let { stringResource(R.string.a11y_working, kind, it) } ?: startingLine
    LiveText(
        text = { progress(item.jobId)?.let { percentLine.replace(PercentSlot, percent(it)) } ?: startingLine },
        widest = percentLine.replace(PercentSlot, percent(100)),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.inset).semantics { text = AnnotatedString(spoken) },
    )
}

/** The one button of a row that needs you: the first of the error's actions this page can do. Off while it waits. */
@Composable
private fun RowAction(code: ErrorCode, item: DownloadItem, row: DownloadRow, details: Map<Long, String>, checking: Boolean, actions: DownloadsActions, site: String) {
    val button = code.jobActions(item.type).firstNotNullOfOrNull { action ->
        when (action) {
            ErrorAction.CHOOSE_QUALITY -> NeededButton(action.text(site), onClick = { actions.onQuality(item.clipId) })
            ErrorAction.TRY_AGAIN, ErrorAction.TRY_NOW ->
                NeededButton(action.text(site), enabled = row.canTryAgain, onClick = { actions.onTry(item.jobId) })
            ErrorAction.CHECK_NOW -> NeededButton(action.text(site), enabled = !checking, onClick = actions.onCheckNow)
            ErrorAction.COPY_DETAILS ->
                if (details.containsKey(item.jobId)) NeededButton(action.text(site), onClick = { actions.onCopyDetails(item.jobId) }) else null
            ErrorAction.SET_UP_TEXT, ErrorAction.CHECK_CODE -> NeededButton(action.text(site), onClick = { actions.onTextHelp(item.clipId) })
            ErrorAction.PASTE_TEXT -> NeededButton(action.text(site), onClick = { actions.onAddText(item.clipId) })
            ErrorAction.FREE_UP_SPACE -> NeededButton(action.text(site), onClick = actions.onFreeSpace)
            else -> null
        }
    } ?: return
    SmallTonalButton(button.label, button.onClick, Modifier.padding(top = Spacing.small), enabled = button.enabled)
}

private class NeededButton(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

@Composable
private fun StatusLine(text: String) {
    Text(text, Modifier.padding(top = Spacing.inset), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun SlowLine(site: String) {
    Text(stringResource(R.string.clip_slow, site), Modifier.padding(top = Spacing.inset), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "Video, 188 MB". Without the file (removed since), a video still says its quality. */
@Composable
private fun doneLine(row: DownloadRow, kind: String): String {
    row.sizeBytes?.let { return stringResource(R.string.dl_line_done, kind, Formatter.formatShortFileSize(LocalContext.current, it)) }
    val quality = row.item.quality ?: return kind
    val label = when (quality) {
        VideoQuality.BEST -> R.string.quality_short_1080
        VideoQuality.P720 -> R.string.quality_720
        VideoQuality.P480 -> R.string.quality_480
        VideoQuality.DATA_SAVER -> R.string.quality_short_360
    }
    return stringResource(R.string.dl_line_done, kind, stringResource(label))
}

/** Above this text scale the site name does not fit in the 56 dp picture: the row then shows the icon only. */
private const val LargeTextScale = 1.3f

/** Stands in for the percentage in a line that is formatted in composition. */
private const val PercentSlot = "\u0001"
