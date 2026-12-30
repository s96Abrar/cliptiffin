package app.cliptiffin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.core.JobType
import app.cliptiffin.data.Slot
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors

/** A slot that is empty or waiting has no pill. */
internal val Slot.hasPill: Boolean
    get() = status == SlotStatus.STORED || status == SlotStatus.WORKING || (status == SlotStatus.FAILED && error != ErrorCode.CANCELLED)

/**
 * What a clip has on this phone (design brief section 3.2). Not buttons; the row is the target and says the same
 * to TalkBack. [progress] is read only while drawing. [oneLine]: when their words don't fit side by side, all of them
 * go without, and the symbols say what is there.
 */
@Composable
fun MediaPills(slots: List<Slot>, progress: (JobType) -> Int?, modifier: Modifier = Modifier, oneLine: Boolean = false) {
    val shown = slots.filter { it.hasPill }
    if (oneLine) {
        Layout(
            listOf({ PillRow(shown, progress, words = true) }, { PillRow(shown, progress, words = false) }),
            modifier.clearAndSetSemantics {},
        ) { (worded, bare), constraints ->
            val fits = worded.first().maxIntrinsicWidth(Constraints.Infinity) <= constraints.maxWidth
            val row = (if (fits) worded else bare).first().measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(row.width, row.height) { row.place(0, 0) }
        }
        return
    }
    FlowRow(
        modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        shown.forEach { StoredPill(it, progress) }
    }
}

@Composable
private fun PillRow(slots: List<Slot>, progress: (JobType) -> Int?, words: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { slots.forEach { StoredPill(it, progress, words = words) } }
}

@Composable
fun StoredPill(slot: Slot, progress: (JobType) -> Int?, modifier: Modifier = Modifier, words: Boolean = true) {
    val clip = MaterialTheme.clipColors
    val colors = MaterialTheme.colorScheme
    val kind = kindName(slot.type)
    val currentProgress by rememberUpdatedState(progress)
    val background = when (slot.status) {
        SlotStatus.WORKING -> Modifier
            .drawBehind {
                drawRect(clip.raised)
                val filled = size.width * ((currentProgress(slot.type) ?: 0) / 100f).coerceIn(0f, 1f)
                val left = if (layoutDirection == LayoutDirection.Rtl) size.width - filled else 0f
                drawRect(clip.workingFill, Offset(left, 0f), Size(filled, size.height))
            }
            .border(1.dp, clip.workingEdge, Corners.full)
        SlotStatus.FAILED -> Modifier.border(1.5.dp, colors.error, Corners.full)
        else -> Modifier.background(clip.stored)
    }
    val content = when (slot.status) {
        SlotStatus.WORKING -> colors.onSurface
        SlotStatus.FAILED -> colors.error
        else -> clip.onStored
    }
    Row(
        modifier
            .clip(Corners.full)
            .then(background)
            .heightIn(min = Sizes.pill)
            .padding(start = if (words) 8.dp else 12.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            // Without words the symbol has to say which of the three it is; that it failed, its colour and edge say.
            painterResource(if (slot.status == SlotStatus.FAILED && words) R.drawable.ic_error else kindIcon(slot.type)),
            contentDescription = null,
            modifier = Modifier.size(Sizes.iconPill),
            tint = content,
        )
        if (!words) return@Row
        val style = MaterialTheme.typography.labelMedium
        // False until the first percentage, then true: the only thing here that is composed again.
        val known by remember(slot.type) { derivedStateOf { currentProgress(slot.type) != null } }
        if (slot.status == SlotStatus.WORKING && known) {
            val percent = rememberPercentText()
            val pattern = stringResource(R.string.pill_working)
            LiveText({ pattern.format(kind, percent(currentProgress(slot.type) ?: 0)) }, pattern.format(kind, percent(88)), style, content)
        } else {
            Text(if (slot.status == SlotStatus.FAILED) stringResource(R.string.pill_failed, kind) else kind, color = content, style = style)
        }
    }
}
