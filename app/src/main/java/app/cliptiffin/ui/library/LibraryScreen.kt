package app.cliptiffin.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.ui.components.EmptyState
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.theme.Spacing

/** S-01. Only its empty state until step P4.4. */
@Composable
fun LibraryScreen(padding: PaddingValues, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        ScreenTitle(stringResource(R.string.lib_title), Modifier.padding(start = Spacing.sheetEdge, top = Spacing.item))
        EmptyState(stringResource(R.string.lib_empty_title), body = stringResource(R.string.lib_empty_body))
    }
}
