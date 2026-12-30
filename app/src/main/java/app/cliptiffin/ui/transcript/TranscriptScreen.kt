package app.cliptiffin.ui.transcript

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.TranscriptSource
import app.cliptiffin.data.TranscriptView
import app.cliptiffin.transcript.Segment
import app.cliptiffin.ui.clip.plays
import app.cliptiffin.ui.components.ClipIconButton
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.components.clipTitle
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.siteName
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import java.util.Locale
import kotlinx.coroutines.delay

/** What S-04 does. [onPicture] is the picture of the clip page; [onLine] is only called for a line that can open YouTube. */
@Immutable
class TranscriptActions(
    val onBack: () -> Unit = {}, val onLine: (Segment) -> Unit = {}, val onPicture: () -> Unit = {}, val onFind: (String) -> Unit = {}, val onMove: (Int) -> Unit = {},
    val onTimes: () -> Unit = {}, val onSave: (srt: Boolean) -> Unit = {}, val onReplace: () -> Unit = {}, val onRemove: () -> Unit = {},
    val onCopy: () -> Unit = {}, val onShare: () -> Unit = {}, val onGetText: () -> Unit = {},
)

/** S-04: the text of a clip, with its find, its menu and the buttons for copying and sharing. */
@Composable
fun TranscriptScreen(state: TranscriptUiState, actions: TranscriptActions, modifier: Modifier = Modifier) {
    var finding by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val closeFind = {
        finding = false
        query = ""
        actions.onFind("")
    }
    // Back ends the find first; only then does it leave the screen. Without a text there is no find to end.
    val found = finding && state is TranscriptUiState.Ready
    BackHandler(enabled = found, onBack = closeFind)
    // After Android closed the app the field still has its words, and the new model has to hear them again.
    LaunchedEffect(state is TranscriptUiState.Ready) {
        if (state is TranscriptUiState.Ready && finding && query.isNotEmpty() && state.query.isEmpty()) actions.onFind(query)
    }
    val density = LocalDensity.current
    var barHeight by remember { mutableStateOf(Sizes.readerBar) }
    var bottomHeight by remember { mutableStateOf(Sizes.readerBar) }

    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = Sizes.maxContent).fillMaxSize()) {
            val top: Dp = barHeight
            val bottom: Dp = bottomHeight
            when (state) {
                TranscriptUiState.Gone -> Unit
                is TranscriptUiState.Ready -> TranscriptLines(
                    state, actions.onLine, Modifier.fillMaxSize(),
                    padding = PaddingValues(top = top + Spacing.item, bottom = bottom),
                    header = { Header(state, actions.onPicture) },
                )
                TranscriptUiState.Loading -> LoadingLines(top)
                TranscriptUiState.Missing -> Box(Modifier.fillMaxSize().padding(top = top)) {
                    EmptyState(stringResource(R.string.text_gone)) { MainButton(stringResource(R.string.text_gone_button), actions.onGetText) }
                }
            }
            Column(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().background(MaterialTheme.colorScheme.background).onSizeChanged {
                    barHeight = with(density) { it.height.toDp() }
                }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)),
            ) {
                Bar(state, finding, query, actions, onOpenFind = { finding = true }, onQuery = { query = it; actions.onFind(it) }, onClose = if (found) closeFind else actions.onBack)
                if (state is TranscriptUiState.Ready && state.query.isNotBlank() && state.matches.isEmpty()) {
                    Text(
                        stringResource(R.string.text_find_none, state.query),
                        Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.small).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (state is TranscriptUiState.Ready) {
                Buttons(
                    onCopy = actions.onCopy,
                    onShare = actions.onShare,
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().onSizeChanged { bottomHeight = with(density) { it.height.toDp() } },
                )
            }
        }
    }
}

@Composable
internal fun Bar(
    state: TranscriptUiState, finding: Boolean, query: String, actions: TranscriptActions,
    onOpenFind: () -> Unit, onQuery: (String) -> Unit, onClose: () -> Unit,
) {
    val ready = state as? TranscriptUiState.Ready
    var menu by remember { mutableStateOf(false) }
    var askRemove by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.readerBar).padding(horizontal = Spacing.inset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClipIconButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), onClose)
        if (finding && ready != null) {
            FindField(query, onQuery, Modifier.weight(1f).padding(horizontal = Spacing.small))
            if (ready.matches.isNotEmpty()) {
                Text(
                    stringResource(R.string.text_find_count, ready.currentMatch + 1, ready.matches.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    // Said again after "next" and "previous": TalkBack can't see the mark move.
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            ClipIconButton(R.drawable.ic_keyboard_arrow_up, stringResource(R.string.a11y_previous), { actions.onMove(-1) }, enabled = ready.matches.isNotEmpty())
            ClipIconButton(R.drawable.ic_keyboard_arrow_down, stringResource(R.string.a11y_next), { actions.onMove(1) }, enabled = ready.matches.isNotEmpty())
        } else {
            Spacer(Modifier.weight(1f))
            if (ready != null) {
                ClipIconButton(R.drawable.ic_search, stringResource(R.string.a11y_find), onOpenFind)
                Box {
                    ClipIconButton(R.drawable.ic_more_vert, stringResource(R.string.a11y_menu), { menu = true })
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (ready.hasTimes) {
                            DropdownMenuItem(
                                text = { Text(stringResource(if (ready.showTimes) R.string.text_hide_times else R.string.text_show_times)) },
                                onClick = { menu = false; actions.onTimes() },
                            )
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.text_save_txt)) }, onClick = { menu = false; actions.onSave(false) })
                        if (ready.hasTimes) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.text_save_srt)) }, onClick = { menu = false; actions.onSave(true) })
                        }
                        DropdownMenuItem(text = { Text(stringResource(R.string.clip_replace_text)) }, onClick = { menu = false; actions.onReplace() })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.clip_remove_text), color = MaterialTheme.colorScheme.error) },
                            onClick = { menu = false; askRemove = true },
                            colors = MenuDefaults.itemColors(textColor = MaterialTheme.colorScheme.error),
                        )
                    }
                }
            }
        }
    }
    if (askRemove) RemoveTextDialog(onRemove = { askRemove = false; actions.onRemove() }, onCancel = { askRemove = false })
}

/** Asks before a text is removed. Only the red button removes it. Also used by the clip page. */
@Composable
internal fun RemoveTextDialog(onRemove: () -> Unit, onCancel: () -> Unit) {
    ConfirmDialog(
        title = stringResource(R.string.dlg_remove_text_title),
        body = stringResource(R.string.dlg_remove_text_body),
        confirm = stringResource(R.string.dlg_remove_text_button),
        onConfirm = onRemove,
        onCancel = onCancel,
        danger = true,
    )
}

@Composable
private fun FindField(query: String, onQuery: (String) -> Unit, modifier: Modifier) {
    val focus = remember { FocusRequester() }
    // Focus at once: the owner opened the find to type.
    LaunchedEffect(Unit) { focus.requestFocus() }
    // The cursor stands behind words that are there already, as after a turn of the phone.
    var field by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    val hint = stringResource(R.string.text_find_hint)
    BasicTextField(
        value = field,
        onValueChange = { new ->
            val typed = new.text != field.text
            field = new
            if (typed) onQuery(new.text)
        },
        modifier = modifier.heightIn(min = Sizes.touchTarget).focusRequester(focus),
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
        singleLine = true,
        decorationBox = { words ->
            Box(Modifier.heightIn(min = Sizes.touchTarget), contentAlignment = Alignment.CenterStart) {
                if (field.text.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                words()
            }
        },
    )
}

@Composable
private fun Header(state: TranscriptUiState.Ready, onPicture: () -> Unit) {
    // The picture itself says nothing, so the thing to tap carries the words of the clip page's picture.
    val label = if (state.row.plays) stringResource(R.string.action_play) else stringResource(R.string.action_watch_in, siteName(state.row.platform))
    val picture = @Composable {
        Box(Modifier.clickable(role = Role.Button, onClick = onPicture).semantics { contentDescription = label }) {
            ClipPicture(state.row.picture(), Modifier.size(Sizes.readerPicture, Sizes.readerPictureHeight), shape = MaterialTheme.shapes.small)
        }
    }
    val words = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.inset)) {
            Text(clipTitle(state.row), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(sourceLine(state.transcript), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (LargeText.stacks) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.item), verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
            picture()
            words()
        }
    } else {
        Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.item), verticalAlignment = Alignment.Top) {
            Box(Modifier.weight(1f)) { words() }
            Spacer(Modifier.width(Spacing.item))
            picture()
        }
    }
}

/** "From the video's own captions", "Written down by Groq", "Added by you": the source, and the language when it is known. */
@Composable
private fun sourceLine(transcript: TranscriptView): String {
    val language = languageName(transcript.language)
    return when (transcript.source) {
        TranscriptSource.CAPTIONS -> stringResource(R.string.text_source_captions, language)
        TranscriptSource.AUTO_CAPTIONS -> stringResource(R.string.text_source_auto, language)
        TranscriptSource.SERVICE -> stringResource(R.string.text_source_groq, language)
        TranscriptSource.IMPORTED -> stringResource(R.string.text_source_added)
    }
}

@Composable
private fun languageName(tag: String?): String {
    val locale = LocalConfiguration.current.locales[0]
    val name = tag?.let { Locale.forLanguageTag(it).getDisplayName(locale) }
    if (name.isNullOrBlank() || name == tag) return stringResource(R.string.text_language_unknown)
    return name.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
}

/** While the text is read: six grey lines, after a short wait, that don't move. */
@Composable
private fun LoadingLines(top: Dp) {
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_WAIT_MS)
        late = true
    }
    if (!late) return
    Column(Modifier.fillMaxWidth().padding(top = top + Spacing.large, start = Spacing.screenEdge, end = Spacing.screenEdge), verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
        LINE_WIDTHS.forEach { share ->
            Box(Modifier.fillMaxWidth(share).height(Sizes.readerLine).clip(Corners.full).background(MaterialTheme.colorScheme.surfaceContainerHigh))
        }
    }
}

@Composable
private fun Buttons(onCopy: () -> Unit, onShare: () -> Unit, modifier: Modifier) {
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().height(Sizes.readerFade).background(
                Brush.verticalGradient(listOf(MaterialTheme.colorScheme.background.copy(alpha = 0f), MaterialTheme.colorScheme.background)),
            ),
        )
        val copy = @Composable { mod: Modifier -> TonalButton(stringResource(R.string.action_copy_all), onCopy, mod, icon = R.drawable.ic_content_copy, large = true) }
        val share = @Composable { mod: Modifier -> MainButton(stringResource(R.string.action_share), onShare, mod, icon = R.drawable.ic_share) }
        Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).navigationBarsPadding().padding(horizontal = Spacing.screenEdge, vertical = Spacing.item)) {
            // On a phone on its side the two fit next to each other, and stacked they would leave no line of the text.
            if (LargeText.stacks && LocalWindowInfo.current.containerDpSize.height >= Sizes.railBelowHeight) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) {
                    copy(Modifier.fillMaxWidth())
                    share(Modifier.fillMaxWidth())
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.item)) {
                    copy(Modifier.weight(1f))
                    share(Modifier.weight(1f))
                }
            }
        }
    }
}

private const val LOADING_WAIT_MS = 300L
private val LINE_WIDTHS = listOf(1f, 0.92f, 0.78f, 0.97f, 0.62f, 0.85f)
