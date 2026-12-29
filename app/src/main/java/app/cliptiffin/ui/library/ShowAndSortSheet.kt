package app.cliptiffin.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.core.Ready
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibrarySort
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.FadingRow
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.StatusPill
import app.cliptiffin.ui.components.kindName
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** "Show and sort". Nothing changes behind the sheet until the button is tapped; it says how many clips there will be. */
@Composable
fun ShowAndSortSheet(filter: LibraryFilter, amount: @Composable (LibraryFilter) -> Int?, onShow: (LibraryFilter) -> Unit, onClose: () -> Unit) {
    var choice by rememberSaveable(stateSaver = FilterSaver) { mutableStateOf(filter) }
    ClipSheet(onClose) { ShowAndSortBody(choice, { choice = it }, amount(choice), { onShow(choice); onClose() }) }
}

private val FilterSaver = Saver<LibraryFilter, String>({ writeFilter(it) }, ::readFilter)

@Composable
internal fun ShowAndSortBody(choice: LibraryFilter, onChoice: (LibraryFilter) -> Unit, amount: Int?, onShow: () -> Unit) {
    SheetBody(
        stringResource(R.string.filter_title),
        buttons = {
            val text = when (amount) {
                null -> stringResource(R.string.filter_title)
                0 -> stringResource(R.string.filter_show_none)
                else -> pluralStringResource(R.plurals.filter_show, amount, amount)
            }
            MainButton(text, onShow, enabled = amount != 0)
            if (choice.amount > 0) PlainButton(stringResource(R.string.filter_clear), { onChoice(LibraryFilter(tab = choice.tab)) }, Modifier.fillMaxWidth())
        },
    ) {
        Group(stringResource(R.string.sort_heading), oneOf = true) {
            LibrarySort.entries.forEach { sort -> StatusPill(stringResource(sortName(sort)), sort == choice.sort, { onChoice(choice.copy(sort = sort)) }) }
        }
        Group(stringResource(R.string.filter_site_heading), oneOf = true) {
            StatusPill(stringResource(R.string.filter_any), choice.platform == null, { onChoice(choice.copy(platform = null)) })
            Platform.entries.forEach { site -> StatusPill(siteName(site), site == choice.platform, { onChoice(choice.copy(platform = site)) }) }
        }
        // Nothing can be on the phone before downloads work.
        if (Ready.DOWNLOADS) {
            Group(stringResource(R.string.filter_stored_heading)) {
                JobType.entries.forEach { kind ->
                    val on = kind in choice.stored
                    TogglePill(kindName(kind), on, { onChoice(choice.copy(stored = if (on) choice.stored - kind else choice.stored + kind, nothingStored = false)) })
                }
                TogglePill(stringResource(R.string.filter_nothing_stored), choice.nothingStored, { onChoice(choice.copy(stored = emptySet(), nothingStored = !choice.nothingStored)) })
            }
        }
        Group(stringResource(R.string.filter_length_heading)) {
            TogglePill(stringResource(R.string.filter_short), choice.underThreeMinutes, { onChoice(choice.copy(underThreeMinutes = !choice.underThreeMinutes)) })
        }
    }
}

@Composable
private fun ColumnScope.Group(heading: String, oneOf: Boolean = false, content: @Composable FlowRowScope.() -> Unit) {
    Text(
        heading,
        Modifier.padding(top = Spacing.item, bottom = Spacing.inset).semantics { heading() },
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
    )
    FlowRow(if (oneOf) Modifier.selectableGroup() else Modifier, Arrangement.spacedBy(Spacing.small), content = content)
}

/** Like StatusPill, but any number can be on. The tick says so without colour. */
@Composable
private fun TogglePill(text: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.toggleable(on, source, indication = null, role = Role.Checkbox, onValueChange = onChange).semantics { contentDescription = text }.heightIn(min = Sizes.touchTarget),
        Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(Corners.full)
                .background(if (on) colors.primary else colors.surfaceContainerHigh)
                .indication(source, ripple())
                .heightIn(min = Sizes.smallButton)
                .padding(horizontal = Spacing.large)
                .clearAndSetSemantics {},
            Arrangement.spacedBy(Spacing.small),
            Alignment.CenterVertically,
        ) {
            val ink = if (on) colors.onPrimary else colors.onSurface
            if (on) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(Sizes.iconPill), tint = ink)
            Text(text, color = ink, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** What is set, one chip each, to take off without opening the sheet. */
@Composable
internal fun FilterChips(filter: LibraryFilter, onFilter: (LibraryFilter) -> Unit) {
    if (filter.amount == 0) return
    FadingRow(Modifier.fillMaxWidth(), PaddingValues(horizontal = Spacing.screenEdge)) {
        if (filter.sort != LibrarySort.NEWEST) FilterChip(stringResource(sortName(filter.sort))) { onFilter(filter.copy(sort = LibrarySort.NEWEST)) }
        filter.platform?.let { FilterChip(siteName(it)) { onFilter(filter.copy(platform = null)) } }
        filter.stored.forEach { kind -> FilterChip(kindName(kind)) { onFilter(filter.copy(stored = filter.stored - kind)) } }
        if (filter.nothingStored) FilterChip(stringResource(R.string.filter_nothing_stored)) { onFilter(filter.copy(nothingStored = false)) }
        if (filter.underThreeMinutes) FilterChip(stringResource(R.string.filter_short)) { onFilter(filter.copy(underThreeMinutes = false)) }
    }
}

@Composable
private fun FilterChip(text: String, onRemove: () -> Unit) {
    val spoken = stringResource(R.string.a11y_remove_filter, text)
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.clickable(source, indication = null, role = Role.Button, onClick = onRemove).semantics { contentDescription = spoken }.heightIn(min = Sizes.touchTarget),
        Alignment.Center,
    ) {
        Row(
            Modifier
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .indication(source, ripple())
                .padding(start = Spacing.item, top = 6.dp, end = Spacing.small, bottom = 6.dp)
                .clearAndSetSemantics {},
            Arrangement.spacedBy(Spacing.inset),
            Alignment.CenterVertically,
        ) {
            Text(text, style = MaterialTheme.typography.titleSmall)
            Icon(painterResource(R.drawable.ic_close), null, Modifier.size(Sizes.iconSmall))
        }
    }
}

private fun sortName(sort: LibrarySort): Int = when (sort) {
    LibrarySort.NEWEST -> R.string.sort_newest
    LibrarySort.OLDEST -> R.string.sort_oldest
    LibrarySort.SHORTEST -> R.string.sort_shortest
}

/** How many things are set, for the number on the filter button. */
internal val LibraryFilter.amount: Int
    get() = stored.size + listOf(platform != null, nothingStored, underThreeMinutes, sort != LibrarySort.NEWEST).count { it }
