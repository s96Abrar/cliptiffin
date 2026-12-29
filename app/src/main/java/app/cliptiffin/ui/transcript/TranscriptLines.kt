package app.cliptiffin.ui.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.components.Mark
import app.cliptiffin.ui.components.MarkedText
import app.cliptiffin.ui.components.clockText
import app.cliptiffin.ui.components.spokenTime
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/**
 * The lines of S-04 under [header]. Only what can be seen exists, so 50,000 lines open as fast as ten. The list begins at the
 * line of a search result, without scrolling there; after a turn or a restart where the owner left it.
 * Every line finds its own direction, so a Bangla, an Arabic and an English line can follow each other.
 */
@Composable
fun TranscriptLines(
    state: TranscriptUiState.Ready, onLine: (Segment) -> Unit, modifier: Modifier = Modifier,
    list: LazyListState = rememberLinesState(state), padding: PaddingValues = PaddingValues(), header: @Composable () -> Unit,
) {
    val lines = state.transcript.segments
    val current = state.matches.getOrNull(state.currentMatch)
    LaunchedEffect(current, state.query) {
        if (current == null) return@LaunchedEffect
        val seen = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == current + HEADER }
        val height = list.layoutInfo.viewportSize.height
        // Not under the bar, nor under the buttons. A match in the middle of the screen moves nothing.
        if (seen == null || seen.offset < 0 || seen.offset + seen.size > height * 3 / 4) list.scrollToItem(current + HEADER, -height / 4)
    }
    // The language chooses the shapes of some letters, and how TalkBack reads them.
    val locales = remember(state.transcript.language) { state.transcript.language?.let(::LocaleList) }
    val style = MaterialTheme.typography.bodyLarge.copy(localeList = locales)
    // One width for all times, that of the latest one, so that every line's words begin on the same edge.
    val measurer = rememberTextMeasurer()
    val timeStyle = MaterialTheme.typography.labelMedium
    val density = LocalDensity.current
    val timeWidth = remember(lines, timeStyle, density) {
        val latest = clockText(lines.maxOfOrNull { it.startMs }?.coerceAtLeast(0) ?: 0)
        val words = with(density) { measurer.measure(latest, timeStyle, maxLines = 1).size.width.toDp() }
        maxOf(Sizes.timePillWidth, words + Spacing.small * 2)
    }
    SelectionContainer(modifier) {
        LazyColumn(Modifier.fillMaxSize().testTag(LINES), list, padding) {
            item(key = "header") { DisableSelection(header) }
            items(lines.size, contentType = { "line" }) { index ->
                val line = lines[index]
                val places = remember(line.text, state.query) { Highlights.ofPart(line.text, state.query) }
                Line(line, state, onLine, timeWidth) { inside -> MarkedText(line.text, places, if (index == current) Mark.CURRENT else Mark.STORED, style, inside) }
            }
        }
    }
}

/** Where [TranscriptLines] begins. The header is the first item; at any other line it is above the screen. */
@Composable
fun rememberLinesState(state: TranscriptUiState.Ready): LazyListState = rememberLazyListState(if (state.startLine == 0) 0 else state.startLine + HEADER)

@Composable
private fun Line(line: Segment, state: TranscriptUiState.Ready, onLine: (Segment) -> Unit, timeWidth: Dp, words: @Composable (Modifier) -> Unit) {
    val hasTime = line.startMs >= 0
    val opens = hasTime && state.linesOpen
    val resources = LocalResources.current
    val action = if (opens) stringResource(R.string.a11y_open_from, spokenTime(resources, line.startMs)) else null
    val row = Modifier.fillMaxWidth()
        .then(if (opens) Modifier.clickable(onClickLabel = action) { onLine(line) }.heightIn(min = Sizes.touchTarget) else Modifier)
        .padding(horizontal = Spacing.screenEdge, vertical = Spacing.small)
    if (!state.showTimes) {
        Box(row, contentAlignment = Alignment.CenterStart) { words(Modifier.fillMaxWidth()) }
    } else if (LargeText.stacks) {
        // Beside a large time there would be room for one word.
        Column(row, verticalArrangement = Arrangement.spacedBy(Spacing.inset)) {
            if (hasTime) Time(line.startMs, opens, timeWidth)
            words(Modifier.fillMaxWidth())
        }
    } else {
        Row(row, horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
            // A line without a time among others that have one keeps its place.
            Box(Modifier.widthIn(min = timeWidth)) { if (hasTime) Time(line.startMs, opens, timeWidth) }
            words(Modifier.weight(1f))
        }
    }
}

/** Not read by TalkBack: the action of the line says it, in words. */
@Composable
private fun Time(ms: Long, inPill: Boolean, width: Dp) = DisableSelection {
    val pill = if (inPill) Modifier.clip(Corners.full).background(MaterialTheme.colorScheme.surfaceContainerHigh) else Modifier
    Box(
        Modifier.clearAndSetSemantics { }.widthIn(min = width).heightIn(min = Sizes.timePillHeight).then(pill).padding(horizontal = if (inPill) Spacing.small else 0.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(clockText(ms), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

private const val HEADER = 1

/** For tests: the list that scrolls. */
const val LINES = "transcript-lines"
