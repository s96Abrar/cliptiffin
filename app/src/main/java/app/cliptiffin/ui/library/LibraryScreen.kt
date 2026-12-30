package app.cliptiffin.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Badge
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.WatchState
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.LibraryFilter
import app.cliptiffin.data.LibraryTab
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipRowItem
import app.cliptiffin.ui.components.QuestionCard
import app.cliptiffin.ui.components.ContinueCard
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.FadingRow
import app.cliptiffin.ui.components.FinishedCard
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.components.SearchButton
import app.cliptiffin.ui.components.StatusPill
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.playable
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.firstrun.FirstSteps
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/** What the owner can do on S-01. One object for the whole life of the screen, so no row is composed again for it. */
@Immutable
class LibraryActions(
    val onTab: (LibraryTab) -> Unit = {},
    val onFilter: (LibraryFilter) -> Unit = {},
    val onClearFilters: () -> Unit = {},
    val onFilterSheet: () -> Unit = {},
    val onSearch: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    /** Plays the copy on this phone, or opens the site. */
    val onWatch: (ClipRow) -> Unit = {},
    val onOpen: (ClipRow) -> Unit = {},
    val onSelect: (Long) -> Unit = {},
    val onSelectAll: () -> Unit = {},
    val onStopSelecting: () -> Unit = {},
    val onStatus: (Long, WatchState) -> Unit = { _, _ -> },
    val onDelete: (Long) -> Unit = {},
    val onFinished: (Long, Boolean) -> Unit = { _, _ -> },
    /** For the empty library: opens YouTube, or null when it isn't installed. */
    val onOpenYouTube: (() -> Unit)? = null,
    /** Opens the share sheet for the clip. */
    val onShare: (Long) -> Unit = {},
    /** "Tidy up after watching?": true turns the clean-up on, false says no thanks. */
    val onOffer: (Boolean) -> Unit = {},
)

/** S-01. [padding] is the room the bars take. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LibraryUiState,
    now: Long,
    offline: Boolean,
    actions: LibraryActions,
    padding: PaddingValues,
    /** The percentage of a running job, by job id. Read only while drawing. */
    modifier: Modifier = Modifier,
    percent: (Long) -> Int? = { null },
) {
    val ready = state as? LibraryUiState.Ready
    val selecting = ready != null && ready.selected.isNotEmpty()
    val top = rememberTopAppBarState()
    val scrolling = TopAppBarDefaults.enterAlwaysScrollBehavior(top)
    val low = LocalWindowInfo.current.containerDpSize.height < Sizes.railBelowHeight
    LaunchedEffect(selecting) { if (selecting) top.heightOffset = 0f }
    BackHandler(enabled = selecting, onBack = actions.onStopSelecting)

    val direction = LocalLayoutDirection.current
    val start = padding.calculateStartPadding(direction)
    val end = padding.calculateEndPadding(direction)
    Column(
        modifier
            .fillMaxSize()
            .nestedScroll(scrolling.nestedScrollConnection)
            .padding(top = padding.calculateTopPadding()),
    ) {
        Column(Modifier.scrollsAway(top).padding(start = start, end = end)) {
            if (selecting) SelectionTitle(ready.selected.size, actions) else LibraryTitle(low, actions)
            if (!low && !selecting) {
                SearchButton(stringResource(R.string.lib_search_hint), actions.onSearch, Modifier.padding(start = Spacing.screenEdge, top = Spacing.small, end = Spacing.screenEdge))
            }
        }
        Column(Modifier.padding(start = start, end = end)) {
            Pills(ready?.filter ?: LibraryFilter(), ready?.counts.orEmpty(), actions)
            if (ready != null) FilterChips(ready.filter, actions.onFilter)
        }
        if (ready == null) {
            Skeleton(Modifier.padding(start = start, end = end))
        } else {
            val pull = rememberPullToRefreshState()
            PullToRefreshBox(
                isRefreshing = ready.refreshing,
                onRefresh = actions.onRefresh,
                state = pull,
                indicator = { PullIndicator(ready.refreshing, pull, Modifier.align(Alignment.TopCenter)) },
            ) {
                Clips(ready, now, offline, selecting, actions, percent, PaddingValues(start = start, end = end, bottom = padding.calculateBottomPadding() + Spacing.listEnd))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PullIndicator(refreshing: Boolean, pull: androidx.compose.material3.pulltorefresh.PullToRefreshState, modifier: Modifier) {
    PullToRefreshDefaults.LoadingIndicator(
        state = pull,
        isRefreshing = refreshing,
        modifier = modifier,
        containerColor = MaterialTheme.clipColors.raised,
        color = MaterialTheme.colorScheme.primary,
    )
}

/** Moves up out of sight with the list and comes back with the first pull down. Only measures again, never composes. */
@OptIn(ExperimentalMaterial3Api::class)
private fun Modifier.scrollsAway(bar: TopAppBarState) = clipToBounds().layout { measurable, constraints ->
    val content = measurable.measure(constraints)
    if (bar.heightOffsetLimit != -content.height.toFloat()) bar.heightOffsetLimit = -content.height.toFloat()
    val hidden = bar.heightOffset.toInt()
    layout(content.width, (content.height + hidden).coerceAtLeast(0)) { content.place(0, hidden) }
}

@Composable
private fun LibraryTitle(low: Boolean, actions: LibraryActions) {
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.sheetEdge, top = if (low) 0.dp else Spacing.small, end = Spacing.inset),
        Arrangement.spacedBy(Spacing.large),
        Alignment.CenterVertically,
    ) {
        ScreenTitle(stringResource(R.string.lib_title), if (low) Modifier else Modifier.weight(1f))
        if (low) SearchButton(stringResource(R.string.lib_search_hint), actions.onSearch, Modifier.weight(1f))
        ClipIconButton(R.drawable.ic_add, stringResource(R.string.a11y_add), actions.onAdd)
    }
}

@Composable
private fun SelectionTitle(amount: Int, actions: LibraryActions) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.inset, top = Spacing.small, end = Spacing.small), verticalAlignment = Alignment.CenterVertically) {
        ClipIconButton(R.drawable.ic_close, stringResource(R.string.select_done), actions.onStopSelecting)
        Text(
            pluralStringResource(R.plurals.select_count, amount, amount),
            Modifier.weight(1f).padding(start = Spacing.small).semantics { heading(); liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.titleLarge,
        )
        PlainButton(stringResource(R.string.select_all), actions.onSelectAll)
    }
}

@Composable
private fun Pills(filter: LibraryFilter, counts: Map<LibraryTab, Int>, actions: LibraryActions) {
    Row(Modifier.fillMaxWidth().padding(top = Spacing.small), verticalAlignment = Alignment.CenterVertically) {
        FadingRow(Modifier.weight(1f), PaddingValues(start = Spacing.screenEdge)) {
            LibraryTab.entries.forEach { tab ->
                val name = stringResource(tabName(tab))
                val count = if (tab == LibraryTab.NOT_WATCHED || tab == LibraryTab.WATCHING) counts[tab] else null
                StatusPill(
                    name,
                    selected = tab == filter.tab,
                    onClick = { actions.onTab(tab) },
                    count = count,
                    spoken = if (count == null) name else pluralStringResource(R.plurals.a11y_tab_count, count, name, count),
                )
            }
        }
        val set = filter.amount
        Box(Modifier.padding(end = Spacing.inset)) {
            ClipIconButton(
                R.drawable.ic_filter_list,
                if (set == 0) stringResource(R.string.a11y_filter) else pluralStringResource(R.plurals.a11y_filter_on, set, set),
                actions.onFilterSheet,
            )
            if (set > 0) {
                // TalkBack reads the number from the button, so the small count needn't grow with the text size.
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f))) {
                    Badge(
                        Modifier.align(Alignment.TopEnd).padding(Spacing.inset).clearAndSetSemantics {},
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ) { Text(set.toString()) }
                }
            }
        }
    }
}

internal fun tabName(tab: LibraryTab): Int = when (tab) {
    LibraryTab.NOT_WATCHED -> R.string.status_not_watched
    LibraryTab.WATCHING -> R.string.status_watching
    LibraryTab.WATCHED -> R.string.status_watched
    LibraryTab.ALL -> R.string.lib_tab_all
}

@Composable
private fun Clips(state: LibraryUiState.Ready, now: Long, offline: Boolean, selecting: Boolean, actions: LibraryActions, percent: (Long) -> Int?, padding: PaddingValues) {
    val list = rememberLazyGridState()
    ToTheTopWhenChanged(state.filter, list)
    val wide = LocalWindowInfo.current.containerDpSize.width >= Sizes.railFromWidth
    val whole: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }
    LazyVerticalGrid(
        if (wide) GridCells.Adaptive(320.dp) else GridCells.Fixed(1),
        Modifier.fillMaxSize(),
        list,
        contentPadding = padding,
    ) {
        // Always there and always first: a list at its top stays there when a new clip comes in above the others.
        item("top", whole) { Spacer(Modifier.height(Spacing.inset)) }
        if (state.finishCard != null && !selecting) {
            item("finished", whole) {
                val card = state.finishCard
                FinishedCard(
                    clipTitle(card),
                    remember(card) { card.picture() },
                    { actions.onFinished(card.id, true) },
                    { actions.onFinished(card.id, false) },
                    Modifier.moves(this).padding(horizontal = Spacing.screenEdge, vertical = Spacing.small),
                )
            }
        }
        if (state.offerCleanup && !selecting) {
            item("offer", whole) {
                QuestionCard(
                    stringResource(R.string.offer_title),
                    stringResource(R.string.offer_body),
                    stringResource(R.string.action_turn_on),
                    stringResource(R.string.action_no_thanks),
                    { actions.onOffer(true) },
                    { actions.onOffer(false) },
                    Modifier.moves(this).padding(horizontal = Spacing.screenEdge, vertical = Spacing.small),
                )
            }
        }
        if (state.continueRow.isNotEmpty() && !selecting) {
            item("continue", whole) { ContinueRow(state.continueRow, actions, Modifier.moves(this)) }
        }
        if (state.empty != null) {
            item("empty", whole) { Empty(state.empty, state.continueRow.isNotEmpty(), actions, Modifier.moves(this)) }
        }
        items(state.rows, { it.id }, contentType = { "clip" }) { row ->
            SwipeRow(row, row.id in state.selected, selecting, rowLine(row, now, offline), actions, percent, Modifier.moves(this))
        }
    }
}

/** Rows slide when others come or go. With animations off they jump. */
@Composable
private fun Modifier.moves(scope: LazyGridItemScope): Modifier = if (LocalReducedMotion.current) this else with(scope) { this@moves.animateItem() }

/** Another tab or filter starts at its top. Coming back to the screen, or after process death, keeps the place. */
@Composable
private fun ToTheTopWhenChanged(filter: LibraryFilter, list: LazyGridState) {
    val current by rememberUpdatedState(filter)
    LaunchedEffect(list) { snapshotFlow { current }.drop(1).collect { list.scrollToItem(0) } }
}

@Composable
private fun ContinueRow(rows: List<ClipRow>, actions: LibraryActions, modifier: Modifier) {
    val byId by rememberUpdatedState(rows.associateBy { it.id })
    val watch = remember(actions) { { id: Long -> byId[id]?.let(actions.onWatch); Unit } }
    val open = remember(actions) { { id: Long -> byId[id]?.let(actions.onOpen); Unit } }
    Column(modifier) {
        Text(
            stringResource(R.string.lib_continue),
            Modifier.padding(start = Spacing.sheetEdge, top = Spacing.item, bottom = 10.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
        val list = rememberLazyListState()
        // The clip opened last comes to the front, and the row shows it.
        val first = rows.first().id
        LaunchedEffect(first) { list.scrollToItem(0) }
        LazyRow(
            state = list,
            contentPadding = PaddingValues(horizontal = Spacing.screenEdge),
            horizontalArrangement = Arrangement.spacedBy(Spacing.item),
        ) {
            items(rows, { it.id }) { ContinueCard(it, startedLine(it), watch, open) }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/** A row that can be swiped: towards the end marks it watched, towards the start deletes it. */
@Composable
private fun SwipeRow(row: ClipRow, selected: Boolean, selecting: Boolean, line: String, actions: LibraryActions, percent: (Long) -> Int?, modifier: Modifier) {
    // Not saveable: a row that comes back with Undo must not remember that it was swiped away.
    val swipe = remember(row.id) { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { it * SWIPED_AT } }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(swipe) {
        snapshotFlow { swipe.targetValue }.drop(1).collect { if (it != SwipeToDismissBoxValue.Settled) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) }
    }
    SwipeToDismissBox(
        swipe,
        backgroundContent = { SwipeBackground(swipe) },
        modifier = modifier,
        enableDismissFromStartToEnd = row.watchState != WatchState.WATCHED,
        gesturesEnabled = !selecting,
        onDismiss = { to ->
            if (to == SwipeToDismissBoxValue.StartToEnd) actions.onStatus(row.id, WatchState.WATCHED) else actions.onDelete(row.id)
            // Under All a watched clip stays, and deleting may ask first.
            scope.launch { swipe.reset() }
        },
    ) {
        val current by rememberUpdatedState(row)
        val picking by rememberUpdatedState(selecting)
        val watch = remember(actions) { { id: Long -> if (picking) actions.onSelect(id) else actions.onWatch(current) } }
        val open = remember(actions) { { id: Long -> if (picking) actions.onSelect(id) else actions.onOpen(current) } }
        Box(Modifier.background(MaterialTheme.colorScheme.background)) {
            ClipRowItem(
                row, line, watch, open, actions.onSelect,
                // The job's id is in the row: the percentage is read by the bar while it draws.
                progress = { _, type -> row.slots.firstOrNull { it.type == type }?.jobId?.let(percent) },
                selected = selected,
                actions = if (selecting) emptyList() else rowActions(row, actions),
            )
        }
    }
}

@Composable
private fun RowScope.SwipeBackground(swipe: SwipeToDismissBoxState) {
    val watched = swipe.dismissDirection == SwipeToDismissBoxValue.StartToEnd
    if (swipe.dismissDirection == SwipeToDismissBoxValue.Settled) return
    Row(
        Modifier.weight(1f).fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = Spacing.section).clearAndSetSemantics {},
        Arrangement.spacedBy(Spacing.small, if (watched) Alignment.Start else Alignment.End),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(if (watched) R.drawable.ic_check else R.drawable.ic_delete), null, Modifier.size(Sizes.icon))
        Text(stringResource(if (watched) R.string.swipe_watched else R.string.swipe_delete), style = MaterialTheme.typography.labelLarge)
    }
}

/** Everything that can be done by swiping, holding or tapping the picture, for TalkBack (design brief section 11.1). */
@Composable
private fun rowActions(row: ClipRow, actions: LibraryActions): List<CustomAccessibilityAction> {
    val watch = if (row.playable) stringResource(R.string.action_play) else stringResource(R.string.action_watch_in, siteName(row.platform))
    val watched = row.watchState == WatchState.WATCHED
    val mark = stringResource(if (watched) R.string.a11y_mark_not_watched else R.string.a11y_mark_watched)
    val share = stringResource(R.string.action_share)
    val select = stringResource(R.string.a11y_select)
    val delete = stringResource(R.string.action_delete_clip)
    return remember(row, watch, share, actions) {
        listOfNotNull(
            CustomAccessibilityAction(watch) { actions.onWatch(row); true },
            CustomAccessibilityAction(share) { actions.onShare(row.id); true },
            CustomAccessibilityAction(mark) { actions.onStatus(row.id, if (watched) WatchState.NOT_WATCHED else WatchState.WATCHED); true },
            CustomAccessibilityAction(select) { actions.onSelect(row.id); true },
            CustomAccessibilityAction(delete) { actions.onDelete(row.id); true },
        )
    }
}

/** One message for each value; no else, so a new one can't be forgotten. */
@Composable
private fun Empty(empty: LibraryEmpty, somethingStarted: Boolean, actions: LibraryActions, modifier: Modifier) = when (empty) {
    LibraryEmpty.FIRST_USE -> EmptyState(stringResource(R.string.lib_empty_title), modifier, stringResource(R.string.lib_empty_body)) {
        FirstSteps(Modifier.padding(bottom = Spacing.large))
        val youTube = actions.onOpenYouTube
        if (youTube != null) {
            MainButton(stringResource(R.string.first_open_youtube), youTube)
            PlainButton(stringResource(R.string.first_paste), actions.onAdd, Modifier.fillMaxWidth())
        } else {
            MainButton(stringResource(R.string.first_paste), actions.onAdd)
        }
    }
    LibraryEmpty.ALL_WATCHED -> EmptyState(stringResource(R.string.lib_caught_up_title), modifier) {
        TonalButton(stringResource(R.string.lib_caught_up_button), { actions.onTab(LibraryTab.WATCHED) }, Modifier.align(Alignment.Start))
    }
    LibraryEmpty.NO_WATCHING -> EmptyState(stringResource(R.string.lib_empty_watching), modifier)
    LibraryEmpty.NO_WATCHED -> EmptyState(stringResource(R.string.lib_empty_watched), modifier)
    LibraryEmpty.NO_MATCH -> EmptyState(stringResource(R.string.lib_no_match_title), modifier) {
        TonalButton(stringResource(R.string.lib_no_match_button), actions.onClearFilters, Modifier.align(Alignment.Start))
    }
}

/** Three quiet shapes, and only when reading the library takes long enough to be noticed. */
@Composable
private fun Skeleton(modifier: Modifier) {
    var late by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(Durations.SKELETON_AFTER); late = true }
    if (!late) return
    val quiet = MaterialTheme.colorScheme.surfaceContainerHigh
    Column(modifier.padding(horizontal = Spacing.screenEdge, vertical = Spacing.large).clearAndSetSemantics {}, Arrangement.spacedBy(Spacing.betweenRows)) {
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.large)) {
                Box(Modifier.width(Sizes.rowPicture).aspectRatio(16f / 9f).background(quiet, MaterialTheme.shapes.medium))
                Column(Modifier.weight(1f).padding(top = Spacing.inset), Arrangement.spacedBy(Spacing.small)) {
                    Box(Modifier.fillMaxWidth(0.9f).height(Sizes.iconSmall).background(quiet, MaterialTheme.shapes.extraSmall))
                    Box(Modifier.fillMaxWidth(0.5f).height(Spacing.item).background(quiet, MaterialTheme.shapes.extraSmall))
                }
            }
        }
    }
}

private const val SWIPED_AT = 0.35f
