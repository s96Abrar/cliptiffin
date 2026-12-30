package app.cliptiffin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.nav.sharedPicture
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import app.cliptiffin.ui.theme.errorShort
import app.cliptiffin.ui.theme.errorTitle

/**
 * One clip in the library: a card. All cards are equally high, whatever they hold: room for three lines of title, who
 * made it, where it is from, and what is on this phone. From 150 % text on a card is as high as its words need.
 *
 * [meta] is the last line: "Facebook, saved just now", "Stopped at 7:58" or "Getting the title…".
 * [progress] is read only while drawing. Pass the same function to every row and use the row's id as list key.
 * The picture and the rest are two touch targets. TalkBack gets one stop with [actions].
 */
@Composable
fun ClipRowItem(
    row: ClipRow,
    meta: String,
    onPicture: (Long) -> Unit,
    onOpen: (Long) -> Unit,
    onHold: (Long) -> Unit,
    modifier: Modifier = Modifier,
    progress: (Long, JobType) -> Int? = { _, _ -> null },
    selected: Boolean = false,
    actions: List<CustomAccessibilityAction> = emptyList(),
) {
    val pictureOnTop = LargeText.stacks
    val description = rowDescription(row, meta, progress)
    val rowProgress = remember(row.id, progress) { { type: JobType -> progress(row.id, type) } }
    val selectLabel = stringResource(R.string.a11y_select)
    Box(
        modifier
            .fillMaxWidth()
            .then(if (pictureOnTop) Modifier else Modifier.height(cardHeight()))
            .clip(MaterialTheme.shapes.largeIncreased)
            .background(if (selected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.clipColors.raised)
            .combinedClickable(role = Role.Button, onLongClickLabel = selectLabel, onLongClick = { onHold(row.id) }, onClick = { onOpen(row.id) })
            .semantics(mergeDescendants = true) {
                contentDescription = description
                if (selected) this.selected = true
                if (actions.isNotEmpty()) customActions = actions
            },
    ) {
        val picture = @Composable { size: Modifier ->
            Box {
                ClipPicture(
                    remember(row) { row.picture() },
                    size
                        .sharedPicture(row.id)
                        .fillMaxSize()
                        .clearAndSetSemantics {}
                        .clickable { onPicture(row.id) },
                    shape = RectangleShape,
                    frame = if (pictureOnTop) PictureFrame.WIDE else PictureFrame.TALL,
                )
                if (selected) SelectedDisc()
            }
        }
        if (pictureOnTop) {
            Column {
                picture(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                RowWords(row, meta, rowProgress, titleLines = 4, Modifier.padding(Spacing.large))
            }
        } else {
            Row {
                picture(Modifier.width(Sizes.cardPicture).fillMaxHeight())
                RowWords(row, meta, rowProgress, TITLE_LINES, Modifier.fillMaxHeight().padding(horizontal = Spacing.item, vertical = Spacing.item))
            }
        }
    }
}

private const val TITLE_LINES = 3

/** Three lines of title, two small ones and the pills, at the text size of the phone. */
@Composable
internal fun cardHeight(): Dp = with(LocalDensity.current) {
    val type = MaterialTheme.typography
    (type.titleMedium.lineHeight * TITLE_LINES).toDp() + (type.bodySmall.lineHeight * 2).toDp() +
        max(Sizes.pill, type.labelMedium.lineHeight.toDp()) + Spacing.inset + Spacing.small + Spacing.item * 2
}

@Composable
private fun RowWords(row: ClipRow, meta: String, progress: (JobType) -> Int?, titleLines: Int, modifier: Modifier) {
    val sameHeight = !LargeText.stacks
    Column(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Text(
            clipTitle(row),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            maxLines = titleLines,
            overflow = TextOverflow.Ellipsis,
        )
        // The title at the top, everything else at the lower edge: in every card at the same place.
        if (sameHeight) Spacer(Modifier.weight(1f))
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        val small = MaterialTheme.typography.bodySmall
        if (row.author != null) {
            Text(row.author, Modifier.padding(top = 4.dp), color = quiet, style = small, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(meta, Modifier.padding(top = if (row.author == null) 4.dp else 0.dp), color = quiet, style = small, maxLines = if (sameHeight) 1 else Int.MAX_VALUE, overflow = TextOverflow.Ellipsis)
        if (row.slots.any { it.hasPill }) MediaPills(row.slots, progress, Modifier.padding(top = Spacing.small), oneLine = sameHeight)
    }
}

@Composable
private fun SelectedDisc() {
    Box(
        Modifier.padding(6.dp).size(Sizes.icon).background(MaterialTheme.colorScheme.primary, Corners.full),
        Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(Sizes.iconSmall), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/** "{title}. {author}. {site}, {saved when}. 18 minutes. Video on this phone. Text on this phone" */
@Composable
private fun rowDescription(row: ClipRow, meta: String, progress: (Long, JobType) -> Int?): String {
    val resources = LocalResources.current
    val site = siteName(row.platform)
    val parts = buildList {
        add(clipTitle(row))
        row.author?.let { add(it) }
        add(if (row.detailsPending) stringResource(R.string.a11y_details_pending) else meta)
        row.durationMs?.let { add(spokenTime(resources, it)) }
        row.slots.forEach { slot ->
            val kind = kindName(slot.type)
            when {
                !slot.hasPill -> Unit
                slot.status == SlotStatus.STORED -> add(stringResource(R.string.a11y_stored, kind))
                slot.status == SlotStatus.WORKING -> add(stringResource(R.string.a11y_working, kind, quarterStep(row.id, slot.type, progress)))
                else -> add(stringResource(R.string.a11y_failed, kind, rowReason(slot.error ?: ErrorCode.UNKNOWN, site)))
            }
        }
    }
    return remember(parts) { parts.joinToString(". ") }
}

/** A row doesn't know when to try again, so for those errors it says the title, not "Try after". */
@Composable
private fun rowReason(code: ErrorCode, site: String): String = when (code) {
    ErrorCode.BOT_CHECK, ErrorCode.RATE_LIMITED, ErrorCode.SERVICE_LIMIT -> errorTitle(code, site)
    else -> errorShort(code, site)
}

/** 0, 25, 50, 75 or 100, so TalkBack isn't told every percent and the row isn't composed for it. */
@Composable
private fun quarterStep(id: Long, type: JobType, progress: (Long, JobType) -> Int?): Int {
    val current by rememberUpdatedState(progress)
    val step by remember(id, type) { derivedStateOf { (current(id, type) ?: 0) / 25 * 25 } }
    return step
}
