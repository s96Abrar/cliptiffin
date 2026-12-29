package app.cliptiffin.ui.downloads

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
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
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.LiveText
import app.cliptiffin.ui.components.PictureUi
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.SmallTonalButton
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.components.kindName
import app.cliptiffin.ui.components.rememberPercentText
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.ErrorAction
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import app.cliptiffin.ui.theme.text
import app.cliptiffin.ui.theme.texts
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
    val onMobileData: (jobId: Long) -> Unit = {},
    val onTry: (jobId: Long) -> Unit = {},
    val onCheckNow: () -> Unit = {},
    val onCopyDetails: (jobId: Long) -> Unit = {},
    val onNotificationSettings: () -> Unit = {},
    val onCloseHint: () -> Unit = {},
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
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        ScreenTitle(stringResource(R.string.nav_downloads), Modifier.padding(start = Spacing.sheetEdge, top = Spacing.item))
        if (!mayNotify && !state.hintClosed) NotificationHint(actions)
        if (groups.isEmpty()) EmptyState(stringResource(R.string.dl_empty_title), body = stringResource(R.string.dl_empty_body))
        groups.forEach { (group, rows) ->
            GroupHeading(stringResource(group.heading))
            Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge), verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                rows.forEach { row ->
                    JobRow(group, row, progress, details, checking, actions)
                }
            }
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/**
 * Android's question about notifications comes once, at the first download (brief section 8.8). [ask] shows Android's own
 * dialog. The flag is set first, so a question that is cut short by a restart isn't asked again. Nothing waits for the answer.
 */
suspend fun askForNotifications(settings: SettingsRepository, granted: Boolean, ask: () -> Unit) {
    if (granted || settings.settings.first().notificationsAsked) return
    settings.update { it.copy(notificationsAsked = true) }
    ask()
}

private val DownloadGroup.heading: Int
    get() = when (this) {
        DownloadGroup.NOW -> R.string.dl_now
        DownloadGroup.NEXT -> R.string.dl_next
        DownloadGroup.NEEDS_YOU -> R.string.dl_needs_you
        DownloadGroup.DONE_TODAY -> R.string.dl_done_today
    }

/** Notifications are off: one row to say so, and to close it. It is shown until closed. */
@Composable
private fun NotificationHint(actions: DownloadsActions) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.screenEdge, top = Spacing.item, end = Spacing.small, bottom = Spacing.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
            .padding(start = Spacing.item, top = Spacing.small, bottom = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.dl_notif_off), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PlainButton(stringResource(R.string.dl_notif_settings), actions.onNotificationSettings)
        ClipIconButton(R.drawable.ic_close, stringResource(R.string.action_close), actions.onCloseHint)
    }
}

/**
 * One job. The picture and the words open the clip (S-03); the cancel button only where a job can still be stopped.
 * A download's percentage is drawn by [LiveText] and [ClipProgress]: nothing is composed again for it.
 */
@Composable
private fun JobRow(group: DownloadGroup, row: DownloadRow, progress: (Long) -> Int?, details: Map<Long, String>, checking: Boolean, actions: DownloadsActions) {
    val item = row.item
    val context = LocalContext.current
    val kind = kindName(item.type)
    val site = siteName(item.platform)
    val title = item.clipTitle.ifBlank { site }
    val picture = remember(item.thumbPath, item.platform) { PictureUi(item.thumbPath, item.platform, false, null, null, false, null) }
    val cancellable = group == DownloadGroup.NOW || (group == DownloadGroup.NEXT && !waitsForUpdate(item))
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, Corners.row)
            .clickable(role = Role.Button) { actions.onOpen(item.clipId) }
            .padding(start = Spacing.item, top = Spacing.item, bottom = Spacing.item, end = Spacing.small),
        verticalAlignment = Alignment.Top,
    ) {
        ClipPicture(picture, Modifier.size(PictureSize), shape = Corners.row, showLength = false, showDisc = false, showPlayed = false, showSite = LocalDensity.current.fontScale <= LargeTextScale)
        Column(Modifier.weight(1f).padding(horizontal = Spacing.item)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            when (group) {
                DownloadGroup.NOW -> {
                    val starting = stringResource(if (item.stage == JobStage.FINISHING) R.string.slot_finishing else R.string.slot_starting)
                    val percent = rememberPercentText()
                    // The line is formatted here; only the percentage is put in while drawing.
                    val startingLine = stringResource(R.string.dl_line_working, kind, starting)
                    val percentLine = stringResource(R.string.dl_line_working, kind, PercentSlot)
                    LiveText(
                        text = { progress(item.jobId)?.let { percentLine.replace(PercentSlot, percent(it)) } ?: startingLine },
                        widest = percentLine.replace(PercentSlot, percent(100)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.inset),
                    )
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
                        errorBody(error.code, site, time)?.let { StatusLine(it) }
                        RowAction(error.code, item, row, details, checking, actions, site)
                    }
                }
                DownloadGroup.DONE_TODAY -> {
                    StatusLine(doneLine(item, kind))
                }
            }
        }
        if (cancellable) {
            ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_cancel_job, kind), { actions.onCancel(item.jobId) })
        }
    }
}

/** The one button of a row that needs you: the first of the error's actions this page can do. Off while it waits. */
@Composable
private fun RowAction(code: ErrorCode, item: DownloadItem, row: DownloadRow, details: Map<Long, String>, checking: Boolean, actions: DownloadsActions, site: String) {
    val button = code.texts().actions.firstNotNullOfOrNull { action ->
        when (action) {
            ErrorAction.CHOOSE_QUALITY -> NeededButton(action.text(site), onClick = { actions.onQuality(item.clipId) })
            ErrorAction.TRY_AGAIN, ErrorAction.TRY_NOW ->
                NeededButton(action.text(site), enabled = row.canTryAgain, onClick = { actions.onTry(item.jobId) })
            ErrorAction.CHECK_NOW -> NeededButton(action.text(site), enabled = !checking, onClick = actions.onCheckNow)
            ErrorAction.COPY_DETAILS ->
                if (details.containsKey(item.jobId)) NeededButton(action.text(site), onClick = { actions.onCopyDetails(item.jobId) }) else null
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

/** "Video, 720p" for a finished video. A finished audio has no size in the list, so it shows its kind alone. */
@Composable
private fun doneLine(item: DownloadItem, kind: String): String {
    val quality = item.quality ?: return kind
    val label = when (quality) {
        VideoQuality.BEST -> R.string.quality_short_1080
        VideoQuality.P720 -> R.string.quality_720
        VideoQuality.P480 -> R.string.quality_480
        VideoQuality.DATA_SAVER -> R.string.quality_short_360
    }
    return stringResource(R.string.dl_line_done, kind, stringResource(label))
}

private val PictureSize = 56.dp

/** Above this text scale the site name does not fit in the 56 dp picture: the row then shows the icon only. */
private const val LargeTextScale = 1.3f

/** Stands in for the percentage in a line that is formatted in composition. */
private const val PercentSlot = "\u0001"
