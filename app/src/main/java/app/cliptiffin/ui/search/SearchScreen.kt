package app.cliptiffin.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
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
    // With the cursor behind the words, also when the screen opens with some or the phone was turned.
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(state.query, TextRange(state.query.length))) }
    val change = { new: TextFieldValue ->
        val typed = new.text != field.text
        field = new
        if (typed) onType(new.text)
    }
    val put = { words: String -> change(TextFieldValue(words, TextRange(words.length))) }
    // Below the clock, and above the keyboard: the last result must still be reachable while it is up.
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = Sizes.maxContent).fillMaxSize()) {
            SearchField(field, change, { put("") }, onBack)
            val hits = state.hits
            when {
                hits == null -> Recent(state, put, onClearRecent)
                hits.isEmpty() && !state.searching -> EmptyState(
                    title = stringResource(R.string.search_none_title, state.hitsFor),
                    body = stringResource(R.string.search_none_body),
                    edge = Spacing.screenEdge,
                )
                hits.isNotEmpty() -> Hits(state, hits, onOpen)
            }
        }
    }
}

@Composable
private fun SearchField(field: TextFieldValue, onChange: (TextFieldValue) -> Unit, onClear: () -> Unit, onBack: () -> Unit) {
    var focused by rememberSaveable { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    // The keyboard comes up when the screen opens, and not again after a return to it.
    LaunchedEffect(Unit) {
        if (!focused) {
            focused = true
            focus.requestFocus()
        }
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.small).height(Sizes.searchField)
            .clip(Corners.full).background(MaterialTheme.clipColors.raised).padding(start = Spacing.inset, end = Spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClipIconButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), onBack)
        val hint = stringResource(R.string.lib_search_hint)
        BasicTextField(
            value = field,
            onValueChange = onChange,
            // As tall as the pill: a tap above or below the words is a tap on the field.
            modifier = Modifier.weight(1f).fillMaxHeight().padding(horizontal = Spacing.small).focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
            keyboardActions = KeyboardActions.Default,
            // The hint is drawn inside the field, so that TalkBack reads it as the field's name.
            decorationBox = { words ->
                Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    words()
                }
            },
        )
        if (field.text.isNotEmpty()) ClipIconButton(R.drawable.ic_close, stringResource(R.string.a11y_clear), onClear)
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
            GroupHeading(stringResource(R.string.search_recent), Modifier.weight(1f), inset = 0.dp)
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
private fun groupShape(index: Int, count: Int) =
    Corners.connected(first = index == 0, last = index == count - 1, vertical = true)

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
