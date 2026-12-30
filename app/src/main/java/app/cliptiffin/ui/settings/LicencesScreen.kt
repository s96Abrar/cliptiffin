package app.cliptiffin.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.WindowInsets
import app.cliptiffin.R
import app.cliptiffin.data.LicencePart
import app.cliptiffin.ui.components.BackBar
import app.cliptiffin.ui.components.GroupItem
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** S-10a: every part that is shipped, in the order of the list. [parts] is null while it is read. */
@Composable
fun LicencesScreen(parts: List<LicencePart>?, onOpen: (String) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier.widthIn(max = Sizes.maxContent).fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screenEdge, end = Spacing.screenEdge, bottom = Spacing.listEnd),
        ) {
            item { BackBar(onBack) }
            item { ScreenTitle(stringResource(R.string.set_licences)) }
            parts?.let { list ->
                itemsIndexed(list) { index, part ->
                    GroupItem(
                        title = part.version?.let { stringResource(R.string.licence_part, part.name, it) } ?: part.name,
                        index = index,
                        count = list.size,
                        support = part.licence,
                        onClick = { onOpen(part.name) },
                        modifier = Modifier.padding(top = if (index == 0) Spacing.item else Sizes.choiceGap),
                    )
                }
            }
        }
    }
}

/**
 * S-10b: one part. Its licence, its note, the button to its page, then the licence texts, one line to a list item,
 * left to right, so the longest one (1,089 lines) is read in pieces and copied line by line.
 */
@Composable
fun LicenceScreen(part: LicencePart?, lines: List<String>?, onProject: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), contentAlignment = Alignment.TopCenter) {
        SelectionContainer {
            LazyColumn(
                modifier = Modifier.widthIn(max = Sizes.maxContent).fillMaxSize(),
                contentPadding = PaddingValues(start = Spacing.screenEdge, end = Spacing.screenEdge, bottom = Spacing.listEnd),
            ) {
                item { BackBar(onBack) }
                if (part != null) {
                    item {
                        Column(Modifier.fillMaxWidth()) {
                            ScreenTitle(part.version?.let { stringResource(R.string.licence_part, part.name, it) } ?: part.name)
                            Text(part.licence, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                            part.note?.let {
                                Text(it, Modifier.padding(top = Spacing.item), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            PlainButton(stringResource(R.string.licence_open_project), onProject, Modifier.padding(top = Spacing.item), flushStart = true)
                        }
                    }
                }
                lines?.let { list ->
                    items(list) { line ->
                        CompositionLocalProviderLtr {
                            Text(line, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
    }
}

/** Licence texts are left to right whatever the language of the phone. */
@Composable
private fun CompositionLocalProviderLtr(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}
