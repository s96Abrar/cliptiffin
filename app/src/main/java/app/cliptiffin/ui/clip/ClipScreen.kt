package app.cliptiffin.ui.clip

import android.content.Context
import android.text.format.DateFormat
import android.text.format.Formatter
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobState
import app.cliptiffin.core.JobType
import app.cliptiffin.core.MediaKind
import androidx.compose.runtime.saveable.rememberSaveable
import app.cliptiffin.core.MetaState
import app.cliptiffin.core.Ready
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.ClipView
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.jobs.DownloadItem
import app.cliptiffin.share.ShareKind
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.transcript.RemoveTextDialog
import app.cliptiffin.ui.components.FinishedCard
import app.cliptiffin.ui.components.GroupSwitch
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.Notice
import app.cliptiffin.ui.components.NoticeAction
import app.cliptiffin.ui.components.SlotUi
import app.cliptiffin.ui.components.StatusControl
import app.cliptiffin.ui.components.TiffinBox
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.WaitingFor
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.detailsPending
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.playable
import app.cliptiffin.ui.components.portrait
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.library.DeleteQuestion
import app.cliptiffin.ui.library.MenuLine
import app.cliptiffin.ui.storage.ProtectedDialog
import app.cliptiffin.ui.library.savedLine
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.ErrorAction
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle
import app.cliptiffin.ui.theme.jobActions
import app.cliptiffin.ui.theme.text
import app.cliptiffin.ui.theme.texts
import java.util.Date
import kotlinx.coroutines.delay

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
    /** A tap on an empty box. Video without a quality asks first (S-05). */
    val onGet: (JobType) -> Unit = {},
    /** S-05: a long press on an empty video box, and "Change quality". */
    val onChooseQuality: () -> Unit = {},
    val onCancelJob: (Long) -> Unit = {},
    val onMobileData: (Long) -> Unit = {},
    val onTryJob: (Long) -> Unit = {},
    val onCheckUpdate: () -> Unit = {},
    val onCopyDetails: (Long) -> Unit = {},
    val onProtect: (Boolean) -> Unit = {},
    val onRemove: (MediaKind) -> Unit = {},
    /** Opens the video, or only the sound, in the phone's player. */
    val onPlay: (soundOnly: Boolean) -> Unit = {},
    /** Shares the clip; [ShareKind] null opens the sheet with the link chosen. */
    val onShare: (ShareKind?) -> Unit = {},
    /** S-04: the text of the clip. */
    val onRead: () -> Unit = {},
    /** S-12, steps A and B: "Finish setup" and "Check code". */
    val onTextHelp: () -> Unit = {},
    /** S-12, step B: "Add text", also on a text box of a clip that can't be downloaded. */
    val onAddText: () -> Unit = {},
    val onRemoveText: () -> Unit = {},
    /** S-14, from "Free up space" in a failed job's notice. */
    val onFreeSpace: () -> Unit = {},
)

/** What the page reads while it draws, so a running download doesn't compose the page again (TRD section 7.7). */
class ClipLive(val percent: (Long) -> Int?, val hasDetails: (Long) -> Boolean)

/**
 * S-03. [known] is the clip as the list showed it: the picture has to be there in the very first frame, or it
 * couldn't grow out of its row. The rest follows a moment later without a spinner.
 */
@Composable
fun ClipScreen(
    state: ClipUiState,
    known: ClipRow?,
    now: Long,
    actions: ClipActions,
    /** The percentage of a running job: read while drawing only. */
    modifier: Modifier = Modifier,
    percent: (Long) -> Int? = { null },
    /** Whether a failed job has details that "Copy details" can copy. */
    hasDetails: (Long) -> Boolean = { false },
) {
    val ready = state as? ClipUiState.Ready
    val row = ready?.clip?.row ?: known ?: return
    val window = LocalWindowInfo.current.containerDpSize
    val live = ClipLive(percent, hasDetails)
    if (window.width > window.height) Wide(row, ready, now, actions, live, modifier) else Tall(row, ready, now, window, actions, live, modifier)
}

@Composable
private fun Tall(row: ClipRow, ready: ClipUiState.Ready?, now: Long, window: DpSize, actions: ClipActions, live: ClipLive, modifier: Modifier) {
    StatusBarIcons(light = row.thumbPath != null)
    val height = when {
        row.thumbPath == null -> TILE
        row.portrait -> min(window.height * 0.42f, TALLEST)
        else -> min(window.width * 9f / 16f, TALLEST)
    }
    Box(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Above the tint, which starts behind the round corners.
            Hero(row, actions, Corners.heroBottom, Modifier.zIndex(1f).fillMaxWidth().height(height))
            Column(Modifier.fillMaxWidth().tint(row), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(
                    Modifier
                        .widthIn(max = Sizes.maxContent)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(horizontal = Spacing.screenEdge, vertical = Spacing.sheetEdge),
                ) { Details(row, ready, now, actions, live) }
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
        // Stay in reach while the page scrolls under them.
        TopButtons(ready?.clip, actions, Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
    }
}

/** A phone on its side, or a tablet: the picture stays, the rest scrolls beside it. */
@Composable
private fun Wide(row: ClipRow, ready: ClipUiState.Ready?, now: Long, actions: ClipActions, live: ClipLive, modifier: Modifier) {
    Row(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
        Box(Modifier.weight(0.45f).fillMaxHeight().padding(Spacing.large)) {
            val tall = row.thumbPath != null && row.portrait
            Hero(row, actions, MaterialTheme.shapes.extraLarge, Modifier.fillMaxWidth().then(if (tall) Modifier.fillMaxHeight() else Modifier.aspectRatio(16f / 9f)))
            TopButtons(ready?.clip, actions, Modifier.padding(Spacing.inset))
        }
        Column(Modifier.weight(0.55f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(start = Spacing.small, top = Spacing.sheetEdge, end = Spacing.sheetEdge)) {
            Details(row, ready, now, actions, live)
            Spacer(Modifier.padding(top = Spacing.section).windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** The boxes of the page: text only once it is switched on (Ready.TEXT). */
private val kinds get() = if (Ready.TEXT) JobType.entries else listOf(JobType.VIDEO, JobType.AUDIO)

/** The picture: it plays a clip whose video or audio is stored, and otherwise opens the site. */
@Composable
private fun Hero(row: ClipRow, actions: ClipActions, shape: Shape, modifier: Modifier) {
    val tap = pictureTap(row, { actions.onPlay(false) }, actions.onWatch)
    if (row.plays) ClipHero(row, stringResource(R.string.action_play), tap, shape, modifier)
    else ClipHero(row, watchText(row), tap, shape, modifier)
}

/** What a tap on a clip's picture does: plays the stored copy, otherwise opens the site. The clip page and S-04 both use it. */
fun pictureTap(row: ClipRow, play: () -> Unit, watch: () -> Unit): () -> Unit = if (row.plays) play else watch

@Composable
private fun TopButtons(clip: ClipView?, actions: ClipActions, modifier: Modifier) {
    var askRemoveText by remember { mutableStateOf(false) }
    var askKind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    Row(modifier.fillMaxWidth().padding(Spacing.inset), verticalAlignment = Alignment.CenterVertically) {
        PictureButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), actions.onBack)
        Spacer(Modifier.weight(1f))
        if (Ready.WATCH_AND_SHARE) {
            PictureButton(R.drawable.ic_share, stringResource(R.string.action_share), { if (clip != null) actions.onShare(null) })
            Spacer(Modifier.width(Spacing.small))
        }
        Box {
            var open by remember { mutableStateOf(false) }
            PictureButton(R.drawable.ic_more_vert, stringResource(R.string.a11y_menu), { open = clip != null })
            DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.large, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                MenuLine(R.string.action_rename, R.drawable.ic_edit) { open = false; actions.onRename() }
                MenuLine(R.string.action_copy_link, R.drawable.ic_link) { open = false; actions.onCopyLink() }
                if (Ready.TEXT && clip != null) {
                    MenuLine(if (clip.hasTranscript) R.string.clip_replace_text else R.string.clip_add_text, R.drawable.ic_content_paste) { open = false; actions.onAddText() }
                    if (clip.hasTranscript) MenuLine(R.string.clip_remove_text, R.drawable.ic_delete) { open = false; askRemoveText = true }
                }
                if (Ready.DOWNLOADS && clip != null) {
                    clip.video?.let { file ->
                        MenuText(stringResource(R.string.clip_remove_video, fileSize(file.sizeBytes)), R.drawable.ic_delete) {
                            open = false
                            if (file.isProtected) askKind = MediaKind.VIDEO else actions.onRemove(MediaKind.VIDEO)
                        }
                    }
                    clip.audio?.let { file ->
                        MenuText(stringResource(R.string.clip_remove_audio, fileSize(file.sizeBytes)), R.drawable.ic_delete) {
                            open = false
                            if (file.isProtected) askKind = MediaKind.AUDIO else actions.onRemove(MediaKind.AUDIO)
                        }
                    }
                }
                if (clip != null && clip.row.metaState == MetaState.FAILED) {
                    MenuLine(R.string.clip_try_details, R.drawable.ic_refresh) { open = false; actions.onCheckAgain() }
                }
                MenuLine(R.string.action_delete_clip, R.drawable.ic_delete, danger = true) { open = false; actions.onDelete() }
            }
        }
    }
    if (askRemoveText) RemoveTextDialog(onRemove = { askRemoveText = false; actions.onRemoveText() }, onCancel = { askRemoveText = false })
    val kind = askKind
    if (kind != null && clip != null) {
        AskProtectedRemoval(kind, clip, onRemove = { askKind = null; actions.onRemove(kind) }, onCancel = { askKind = null })
    }
}

/** A protected file asks first (`dlg_protected_*`) with its own size. Gone meanwhile: nothing is asked. */
@Composable
private fun AskProtectedRemoval(kind: MediaKind, clip: ClipView, onRemove: () -> Unit, onCancel: () -> Unit) {
    val file = if (kind == MediaKind.VIDEO) clip.video else clip.audio
    if (file != null) ProtectedDialog(fileSize(file.sizeBytes), onRemove, onCancel)
}

@Composable
private fun ColumnScope.Details(row: ClipRow, ready: ClipUiState.Ready?, now: Long, actions: ClipActions, live: ClipLive) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val line = MaterialTheme.typography.bodyMedium
    Column(if (LocalReducedMotion.current) Modifier else Modifier.animateContentSize(MaterialTheme.motionScheme.fastSpatialSpec())) {
        Text(clipTitle(row), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
        if (row.author != null) Text(row.author, Modifier.padding(top = Spacing.inset), color = quiet, style = line)
        Text(savedLine(row, now), Modifier.padding(top = if (row.author == null) Spacing.inset else 0.dp), color = quiet, style = line)
        if (row.detailsPending) Text(stringResource(if (ready?.offline == true) R.string.lib_details_offline else R.string.save_pending), color = quiet, style = line)
    }
    Spacer(Modifier.height(Spacing.sheetEdge))
    if (row.plays) {
        MainButton(stringResource(R.string.action_play), { actions.onPlay(false) }, icon = R.drawable.ic_play_arrow_filled, stored = true)
        Spacer(Modifier.height(Spacing.small))
        TonalButton(watchText(row), actions.onWatch, Modifier.fillMaxWidth(), icon = R.drawable.ic_open_in_new, large = true)
    } else {
        MainButton(watchText(row), actions.onWatch, icon = R.drawable.ic_open_in_new)
    }
    if (ready == null) return
    val error = ready.clip.metaError
    // One notice at a time: the details' one comes first, and only the four codes that show.
    if (error != null && row.metaState == MetaState.FAILED && error in SHOWN_ERRORS) {
        DetailsNotice(error, siteName(row.platform), actions, Modifier.padding(top = Spacing.large))
    } else if (Ready.DOWNLOADS) {
        val failed = kinds.firstNotNullOfOrNull { type -> ready.jobs[type]?.takeIf { it.state == JobState.FAILED && it.error != null } }
        if (failed != null) JobNotice(failed, ready, now, actions, live, Modifier.padding(top = Spacing.large))
    }
    if (Ready.DOWNLOADS) {
        Spacer(Modifier.height(Spacing.section))
        ClipBox(row, ready, now, actions, live)
    }
    Spacer(Modifier.height(Spacing.section))
    if (ready.askFinished) {
        // On a page with files it would stand half behind the navigation bar, and it is what the owner came back to.
        val place = remember { BringIntoViewRequester() }
        var size by remember { mutableStateOf(IntSize.Zero) }
        val below = WindowInsets.navigationBars.getBottom(LocalDensity.current) + with(LocalDensity.current) { Spacing.large.toPx() }
        LaunchedEffect(size, below) {
            if (size != IntSize.Zero) place.bringIntoView(Rect(0f, 0f, size.width.toFloat(), size.height + below))
        }
        FinishedCard(
            clipTitle(row), remember(row) { row.picture() }, { actions.onFinished(true) }, { actions.onFinished(false) },
            Modifier.bringIntoViewRequester(place).onSizeChanged { size = it },
        )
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

/** The video or audio is stored: the page offers to play it. */
internal val ClipRow.plays get() = Ready.WATCH_AND_SHARE && playable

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

/**
 * The heading, the box, the slow line and the Protect row (brief S-03). A tap on a box does what section 3.1 says:
 * empty starts (video asks for a quality first), a waiting, working or stored box opens its menu, a failed one does
 * its first button.
 */
@Composable
private fun ColumnScope.ClipBox(row: ClipRow, ready: ClipUiState.Ready, now: Long, actions: ClipActions, live: ClipLive) {
    val clip = ready.clip
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val context = LocalContext.current
    var menuFor by remember { mutableStateOf<JobType?>(null) }
    var askRemoveText by remember { mutableStateOf(false) }
    var askKind by rememberSaveable { mutableStateOf<MediaKind?>(null) }
    val stored = clip.video != null || clip.audio != null || clip.hasTranscript
    Text(
        stringResource(if (stored) R.string.clip_on_phone else R.string.clip_put_here),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
    )
    if (ready.showSlotHint) {
        Text(stringResource(R.string.clip_box_hint), Modifier.padding(top = Spacing.inset), color = quiet, style = MaterialTheme.typography.bodyMedium)
    }
    // Only a failed job has buttons. They are read here, so a tap on the box runs the first one.
    val buttons = kinds.associateWith { type ->
        ready.jobs[type]?.takeIf { it.state == JobState.FAILED && it.error != null }?.let { jobButtons(it, now, actions, live) }.orEmpty()
    }
    // The site said "not available" for this clip: video and audio can't be had, text stays (brief section 7).
    val blocked = ready.clip.metaError in SHOWN_ERRORS && row.metaState == MetaState.FAILED
    val slots = kinds.map { type ->
        val job = ready.jobs[type]
        SlotUi(
            slot = row.slots.first { it.type == type },
            platform = row.platform,
            quality = ready.quality.takeIf { type == JobType.VIDEO },
            waitingFor = ready.waiting[type] ?: WaitingFor.TURN,
            stage = job?.stage,
            retryAt = clockTime(context, job?.error?.retryAtMs),
            unavailable = blocked,
            playable = if (type == JobType.TRANSCRIPT) Ready.TEXT else Ready.WATCH_AND_SHARE,
            finishSetup = ready.finishSetup,
        )
    }
    fun statusOf(type: JobType): SlotStatus = row.slots.first { it.type == type }.status
    TiffinBox(
        slots = slots,
        progress = { type -> ready.jobs[type]?.jobId?.let(live.percent) },
        onTap = { type ->
            val status = statusOf(type)
            when {
                // Groq's set-up was left half way: the box says "Finish setup" and goes on with it.
                type == JobType.TRANSCRIPT && ready.finishSetup && (status == SlotStatus.EMPTY || status == SlotStatus.FAILED) -> actions.onTextHelp()
                // A text that can't be had from the site: its box asks for the text itself.
                status == SlotStatus.EMPTY -> if (type == JobType.TRANSCRIPT && blocked) actions.onAddText() else actions.onGet(type)
                status == SlotStatus.FAILED -> buttons[type]?.firstOrNull()?.takeIf { it.enabled }?.onClick?.invoke()
                status == SlotStatus.STORED -> when {
                    type == JobType.TRANSCRIPT -> actions.onRead()
                    Ready.WATCH_AND_SHARE -> actions.onPlay(type == JobType.AUDIO)
                    else -> menuFor = type
                }
                else -> menuFor = type
            }
        },
        // A long press on an empty text box does nothing: choosing a quality is for video.
        onHold = { type -> if (statusOf(type) == SlotStatus.EMPTY) { if (type != JobType.TRANSCRIPT) actions.onChooseQuality() } else menuFor = type },
        modifier = Modifier.padding(top = Spacing.item),
        menu = { type ->
            if (menuFor == type) {
                val job = ready.jobs[type]
                val status = statusOf(type)
                DropdownMenu(
                    expanded = true,
                    onDismissRequest = { menuFor = null },
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    if (status == SlotStatus.STORED && type == JobType.TRANSCRIPT) {
                        MenuLine(R.string.action_read, R.drawable.ic_notes) { menuFor = null; actions.onRead() }
                        MenuLine(R.string.action_share, R.drawable.ic_share) { menuFor = null; actions.onShare(shareKindOf(type)) }
                        MenuLine(R.string.clip_remove_text, R.drawable.ic_delete, danger = true) { menuFor = null; askRemoveText = true }
                    } else if (status == SlotStatus.STORED) {
                        if (Ready.WATCH_AND_SHARE) {
                            MenuLine(R.string.action_play, R.drawable.ic_play_arrow_filled) { menuFor = null; actions.onPlay(type == JobType.AUDIO) }
                            MenuLine(R.string.action_share, R.drawable.ic_share) { menuFor = null; actions.onShare(shareKindOf(type)) }
                        }
                        MenuLine(R.string.action_remove_file, R.drawable.ic_delete, danger = true) {
                            menuFor = null
                            val file = if (type == JobType.VIDEO) clip.video else clip.audio
                            if (file?.isProtected == true) askKind = kindOf(type) else actions.onRemove(kindOf(type))
                        }
                    } else if (job != null) {
                        if (status == SlotStatus.QUEUED && ready.waiting[type] == WaitingFor.WIFI) {
                            MenuLine(R.string.action_use_mobile_data, R.drawable.ic_download) { menuFor = null; actions.onMobileData(job.jobId) }
                        }
                        if (status == SlotStatus.WORKING && type == JobType.VIDEO) {
                            MenuLine(R.string.action_choose_quality, R.drawable.ic_high_quality) { menuFor = null; actions.onChooseQuality() }
                        }
                        MenuLine(R.string.action_cancel, R.drawable.ic_close) { menuFor = null; actions.onCancelJob(job.jobId) }
                    }
                }
            }
        },
    )
    if (ready.slow) {
        Text(stringResource(R.string.clip_slow, siteName(row.platform)), Modifier.padding(top = Spacing.item), color = quiet, style = MaterialTheme.typography.bodySmall)
    }
    if (askRemoveText) RemoveTextDialog(onRemove = { askRemoveText = false; actions.onRemoveText() }, onCancel = { askRemoveText = false })
    askKind?.let { kind ->
        AskProtectedRemoval(kind, clip, onRemove = { askKind = null; actions.onRemove(kind) }, onCancel = { askKind = null })
    }
    val files = listOfNotNull(clip.video, clip.audio)
    if (files.isNotEmpty()) {
        GroupSwitch(
            title = stringResource(R.string.clip_protect),
            checked = files.all { it.isProtected },
            onChange = actions.onProtect,
            index = 0,
            count = 1,
            modifier = Modifier.padding(top = Spacing.large),
            support = stringResource(R.string.clip_protect_body),
        )
    }
}

/** The notice of a failed job, below the Watch button (brief section 7). */
@Composable
private fun JobNotice(job: DownloadItem, ready: ClipUiState.Ready, now: Long, actions: ClipActions, live: ClipLive, modifier: Modifier) {
    val error = job.error ?: return
    val code = error.code
    val site = siteName(job.platform)
    val time = clockTime(LocalContext.current, error.retryAtMs)
    val body = if (code == ErrorCode.EXTRACTOR_OUTDATED && !ready.autoUpdate) {
        stringResource(R.string.err_outdated_auto_off, site)
    } else {
        errorBody(code, site, time, error.bytesNeeded?.let { fileSize(it) })
    }
    Notice(errorTitle(code, site), body, jobButtons(job, now, actions, live), modifier)
}

/** The buttons under a failed job. "Try again" waits until its time; "Copy details" only when there are details. */
@Composable
private fun jobButtons(job: DownloadItem, now: Long, actions: ClipActions, live: ClipLive): List<NoticeAction> {
    val error = job.error ?: return emptyList()
    val site = siteName(job.platform)
    return error.code.jobActions(job.type).mapNotNull { action ->
        when (action) {
            ErrorAction.CHOOSE_QUALITY -> NoticeAction(action.text(site), onClick = actions.onChooseQuality)
            ErrorAction.TRY_AGAIN, ErrorAction.TRY_NOW ->
                NoticeAction(action.text(site), enabled = hasPassed(error.retryAtMs, now), onClick = { actions.onTryJob(job.jobId) })
            ErrorAction.CHECK_NOW -> NoticeAction(action.text(site), onClick = actions.onCheckUpdate)
            ErrorAction.WATCH_IN_SITE -> NoticeAction(action.text(site), onClick = actions.onWatch)
            ErrorAction.SET_UP_TEXT, ErrorAction.CHECK_CODE -> NoticeAction(action.text(site), onClick = actions.onTextHelp)
            ErrorAction.PASTE_TEXT -> NoticeAction(action.text(site), onClick = actions.onAddText)
            ErrorAction.FREE_UP_SPACE -> NoticeAction(action.text(site), onClick = actions.onFreeSpace)
            ErrorAction.COPY_DETAILS ->
                if (live.hasDetails(job.jobId)) NoticeAction(action.text(site), onClick = { actions.onCopyDetails(job.jobId) }) else null
            else -> null
        }
    }
}

/** True from [time] on. Wakes the screen then, so "Try again" doesn't stay off while the owner looks at it. */
@Composable
private fun hasPassed(time: Long?, now: Long): Boolean {
    if (time == null || time <= now) return true
    var passed by remember(time, now) { mutableStateOf(false) }
    LaunchedEffect(time, now) {
        delay(time - now)
        passed = true
    }
    return passed
}

@Composable
private fun MenuText(text: String, @DrawableRes icon: Int, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        { Text(text, color = ink, style = MaterialTheme.typography.bodyLarge) },
        onClick,
        leadingIcon = { Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = ink) },
    )
}

@Composable
internal fun fileSize(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** A clock time in the phone's own format, or nothing. */
internal fun clockTime(context: Context, ms: Long?): String = ms?.let { DateFormat.getTimeFormat(context).format(Date(it)) }.orEmpty()

private fun kindOf(type: JobType): MediaKind = if (type == JobType.VIDEO) MediaKind.VIDEO else MediaKind.AUDIO

private fun shareKindOf(type: JobType): ShareKind = when (type) {
    JobType.VIDEO -> ShareKind.VIDEO
    JobType.AUDIO -> ShareKind.AUDIO
    JobType.TRANSCRIPT -> ShareKind.TEXT
}

private val TILE = 232.dp
private val TALLEST = 400.dp
private val TINT = 160.dp
private val BEHIND_CORNERS = 28.dp
