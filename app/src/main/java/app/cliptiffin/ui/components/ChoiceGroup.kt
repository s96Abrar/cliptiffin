package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes

/**
 * One choice out of a few, as connected buttons. With large text, or when a label doesn't fit, the same choice
 * becomes full-width radio rows.
 */
@Composable
fun <T> ChoiceGroup(options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String, modifier: Modifier = Modifier) {
    val labels = options.map { label(it) }
    val style = MaterialTheme.typography.titleSmall
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val room = with(density) { (maxWidth - Sizes.choiceGap * (options.size - 1)).toPx() / options.size - (SidePadding * 2).toPx() }
        val fits = remember(labels, room, style, density) { labels.all { measurer.measure(it, style, maxLines = 1).size.width <= room } }
        if (density.fontScale < LargeText.CHOICES_STACK && fits) {
            Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(Sizes.choiceGap)) {
                options.forEachIndexed { index, option ->
                    val shape = remember(index, options.size) { Corners.connected(index == 0, index == options.lastIndex, vertical = false) }
                    ToggleButton(
                        checked = option == selected,
                        onCheckedChange = { if (option != selected) onSelect(option) },
                        modifier = Modifier.weight(1f).heightIn(min = Sizes.button).semantics { role = Role.RadioButton },
                        shapes = ToggleButtonShapes(shape = shape, pressedShape = MaterialTheme.shapes.large, checkedShape = Corners.full),
                        colors = ToggleButtonDefaults.colors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            checkedContainerColor = MaterialTheme.colorScheme.primary,
                            checkedContentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        elevation = null,
                        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 8.dp),
                    ) {
                        Text(labels[index], style = style, maxLines = 1, textAlign = TextAlign.Center)
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                options.forEachIndexed { index, option -> RadioRow(labels[index], option == selected, { onSelect(option) }) }
            }
        }
    }
}

private val SidePadding = 8.dp

/** One line of a choice. The whole row is the target. [support] is a second line, such as a size. */
@Composable
fun RadioRow(text: String, selected: Boolean, onSelect: () -> Unit, modifier: Modifier = Modifier, support: String? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.choiceRow)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = MaterialTheme.colorScheme.primary, unselectedColor = MaterialTheme.colorScheme.outline),
        )
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            if (support != null) Text(support, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
