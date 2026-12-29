package app.cliptiffin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.data.FoundIn
import app.cliptiffin.data.SearchHit
import app.cliptiffin.transcript.Highlights
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.GroupHeading
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.Mark
import app.cliptiffin.ui.components.MarkedText
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.clockText
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

/** S-08: search by a title, an author, or what was said. [onOpen] gets the hit that was tapped. */
@Composable
fun SearchScreen(state: SearchUiState, onType: (String) -> Unit, onOpen: (SearchHit) -> Unit, onClearRecent: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = Sizes.maxContent).fillMaxSize()) {
            SearchField(state, onType, onBack)
            val hits = state.hits
            when {
                hits == null -> Recent(state, onType, onClearRecent)
                hits.isEmpty() && !state.searching -> EmptyState(
                    title = stringResource(R.string.search_none_title, state.hitsFor),
                    body = stringResource(R.string.search_none_body),
                )
                hits.isNotEmpty() -> Hits(state, hits, onOpen)
            }
        }
    }
}

@Composable
private fun SearchField(state: SearchUiState, onType: (String) -> Unit, onBack: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(state.query) }
    var focused by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    // The keyboard comes up when the screen opens, and not again after a return to it.
    LaunchedEffect(Unit) {
        if (!focused) {
            focused = true
            focus.requestFocus()
        }
    }
    val change = { new: String ->
        text = new
        onType(new)
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.small).height(Sizes.searchField)
            .clip(Corners.full).background(MaterialTheme.clipColors.raised).padding(start = Spacing.inset, end = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClipIconButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), onBack)
        Box(Modifier.weight(1f).padding(horizontal = Spacing.small), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) {
                Text(stringResource(R.string.lib_search_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            BasicTextField(
                value = text,
                onValueChange = change,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions.Default,
            )
        }
        if (text.isNotEmpty()) ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_clear), { change("") })
    }
}

/** Before a search: the words that were searched for before, or a hint. */
@Composable
private fun Recent(state: SearchUiState, onType: (String) -> Unit, onClearRecent: () -> Unit) {
    if (state.recent.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(Spacing.sheetEdge), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.search_prompt), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Column(Modifier.fillMaxSize().padding(horizontal = Spacing.screenEdge)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GroupHeading(stringResource(R.string.search_recent), Modifier.weight(1f))
            PlainButton(stringResource(R.string.search_clear_recent), onClearRecent)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Sizes.choiceGap)) {
            itemsIndexed(state.recent) { index, words ->
                GroupItem(words, index, state.recent.size, onClick = { onType(words) })
            }
        }
    }
}

@Composable
private fun Hits(state: SearchUiState, hits: List<SearchHit>, onOpen: (SearchHit) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Text(
            pluralStringResource(R.plurals.search_count, hits.size, hits.size),
            Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.small).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Spacing.screenEdge, vertical = Spacing.small),
            verticalArrangement = Arrangement.spacedBy(Sizes.choiceGap),
        ) {
            itemsIndexed(hits, key = { _, hit -> hit.row.id }) { index, hit ->
                Hit(hit, state.hitsFor, shape = groupShape(index, hits.size), onClick = { onOpen(hit) })
            }
        }
    }
}

/** Round at the outside of the list, nearly square inside, as the groups of the settings. */
private fun groupShape(index: Int, count: Int) = RoundedCornerShape(
    topStart = if (index == 0) Corners.groupOuter else Corners.groupInner,
    topEnd = if (index == 0) Corners.groupOuter else Corners.groupInner,
    bottomStart = if (index == count - 1) Corners.groupOuter else Corners.groupInner,
    bottomEnd = if (index == count - 1) Corners.groupOuter else Corners.groupInner,
)

@Composable
private fun Hit(hit: SearchHit, typed: String, shape: Shape, onClick: () -> Unit) {
    val row = hit.row
    val title = row.title
    val shown = remember(hit, typed) { if (hit.foundIn == FoundIn.TEXT) Highlights.around(hit, typed) else null }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(MaterialTheme.clipColors.raised).clickable(onClick = onClick).padding(Spacing.item),
        horizontalArrangement = Arrangement.spacedBy(Spacing.item),
    ) {
        ClipPicture(row.picture(), Modifier.size(Sizes.searchPicture, Sizes.searchPictureHeight), shape = MaterialTheme.shapes.small)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.inset)) {
            when (hit.foundIn) {
                FoundIn.TITLE -> MarkedWords(title.orEmpty(), typed, Mark.UNDERLINE, MaterialTheme.typography.titleSmall)
                else -> Text(clipTitle(row), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (row.author != null) {
                if (hit.foundIn == FoundIn.AUTHOR) MarkedWords(row.author, typed, Mark.UNDERLINE, MaterialTheme.typography.bodyMedium)
                else Text(row.author, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(where(hit), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (shown != null) MarkedText(shown.text, shown.places, Mark.STORED, MaterialTheme.typography.bodyMedium, maxLines = 3)
        }
    }
}

@Composable
private fun MarkedWords(text: String, typed: String, mark: Mark, style: TextStyle) {
    MarkedText(text, Highlights.ofWords(text, typed), mark, style, maxLines = 2)
}

/** Where the words were found, with the time of the line when there is one. */
@Composable
private fun where(hit: SearchHit): String = when (hit.foundIn) {
    FoundIn.TITLE -> stringResource(R.string.search_in_title)
    FoundIn.AUTHOR -> stringResource(R.string.search_in_author)
    FoundIn.TEXT -> {
        val line = hit.lines.getOrNull(if (hit.segmentIndex == 0) 0 else 1)
        when {
            line == null || line.startMs < 0 -> stringResource(R.string.search_in_text_no_time)
            else -> stringResource(R.string.search_in_text, clockText(line.startMs))
        }
    }
}
