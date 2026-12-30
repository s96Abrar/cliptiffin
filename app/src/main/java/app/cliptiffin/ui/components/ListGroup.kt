package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItemColors
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.ListItemShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

/** The small heading above a group. */
@Composable
fun GroupHeading(text: String, modifier: Modifier = Modifier, inset: Dp = Spacing.inset) {
    Text(
        text,
        modifier.padding(start = inset, top = Spacing.betweenGroups, end = Spacing.inset, bottom = Spacing.small).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** For groups outside a lazy list. In a LazyColumn, space the items [Sizes.choiceGap] apart instead. */
@Composable
fun ListGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Sizes.choiceGap), content = content)
}

/**
 * Item [index] of [count] in a group. Round at the outside of the group, nearly square inside.
 * [endButton] is an icon button; it stands closer to the edge than other [trailing] content. [below] adds
 * progress or a button under the words; the picture then stays at the top.
 */
@Composable
fun GroupItem(
    title: String,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    support: String? = null,
    oneLine: Boolean = false,
    onClick: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    endButton: @Composable (() -> Unit)? = null,
    /** Removes something: the words are red. */
    danger: Boolean = false,
    below: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val content = @Composable { GroupWords(title, support, oneLine, below, danger) }
    val tall = modifier.fillMaxWidth().heightIn(min = Sizes.listItem)
    val end = endButton?.let { { EndButtonSlot(tall = below != null && leading != null, it) } } ?: trailing
    val padding = if (endButton == null) GroupPadding else ButtonPadding
    val alignment = if (below == null) Alignment.CenterVertically else Alignment.Top
    if (onClick == null) {
        SegmentedListItem(
            shapes = groupShapes(index, count),
            modifier = tall,
            leadingContent = leading?.let { { LeadingSlot(it) } },
            trailingContent = end,
            verticalAlignment = alignment,
            colors = groupColors(),
            contentPadding = padding,
            content = content,
        )
    } else {
        SegmentedListItem(
            onClick = onClick,
            shapes = groupShapes(index, count),
            modifier = tall,
            leadingContent = leading?.let { { LeadingSlot(it) } },
            trailingContent = end,
            verticalAlignment = alignment,
            colors = groupColors(),
            contentPadding = padding,
            content = content,
        )
    }
}

/**
 * A setting that is on or off. The whole row is the switch. [inSheet]: a sheet is as white as a group, so there the
 * row gets the grey of the other choices. Without it, nothing shows why its words stand further in than the rest.
 */
@Composable
fun GroupSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    support: String? = null,
    enabled: Boolean = true,
    leading: @Composable (() -> Unit)? = null,
    inSheet: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val change = { on: Boolean ->
        haptics.performHapticFeedback(if (on) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onChange(on)
    }
    SegmentedListItem(
        checked = checked,
        onCheckedChange = change,
        shapes = groupShapes(index, count),
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.listItem),
        enabled = enabled,
        leadingContent = leading?.let { { LeadingSlot(it) } },
        trailingContent = { ClipSwitch(checked, enabled) },
        verticalAlignment = Alignment.CenterVertically,
        colors = groupColors(if (inSheet) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.clipColors.raised),
        contentPadding = GroupPadding,
    ) { GroupWords(title, support, oneLine = false, below = null, danger = false) }
}

/** Looks only; the row around it is the control. Ink when on, never yellow. */
@Composable
internal fun ClipSwitch(checked: Boolean, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = colors.onPrimary,
            checkedTrackColor = colors.primary,
            uncheckedThumbColor = colors.outline,
            uncheckedTrackColor = colors.surfaceContainerHighest,
            uncheckedBorderColor = colors.outline,
        ),
    )
}

/** Material leaves 12 dp after the leading content. The brief has 16. */
@Composable
private fun LeadingSlot(content: @Composable () -> Unit) {
    Box(Modifier.padding(end = 4.dp)) { content() }
}

/** Beside a picture that stays at the top, the button is level with the middle of the picture. */
@Composable
private fun EndButtonSlot(tall: Boolean, content: @Composable () -> Unit) {
    Box(if (tall) Modifier.heightIn(min = Sizes.listPicture) else Modifier, Alignment.Center) { content() }
}

private val GroupPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
private val ButtonPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 6.dp, bottom = 14.dp)

@Composable
private fun GroupWords(title: String, support: String?, oneLine: Boolean, below: @Composable (ColumnScope.() -> Unit)?, danger: Boolean) {
    Column {
        Text(
            title,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
            maxLines = if (oneLine && !LargeText.stacks) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
        )
        if (support != null) Text(support, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        if (below != null) below()
    }
}

@Composable
private fun groupColors(container: Color = MaterialTheme.clipColors.raised): ListItemColors {
    val colors = MaterialTheme.colorScheme
    return ListItemDefaults.segmentedColors(
        containerColor = container,
        contentColor = colors.onSurface,
        leadingContentColor = colors.onSurface,
        trailingContentColor = colors.onSurface,
        selectedContainerColor = container,
        selectedContentColor = colors.onSurface,
        selectedLeadingContentColor = colors.onSurface,
        selectedTrailingContentColor = colors.onSurface,
    )
}

@Composable
private fun groupShapes(index: Int, count: Int): ListItemShapes {
    val pressed = MaterialTheme.shapes.large
    return remember(index, count, pressed) {
        val shape = Corners.connected(index == 0, index == count - 1, vertical = true, outer = GroupOuter, inner = GroupInner)
        ListItemShapes(shape, shape, pressed, pressed, shape, pressed)
    }
}

private val GroupOuter = 20.dp
private val GroupInner = 4.dp
