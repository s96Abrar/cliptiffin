package app.cliptiffin.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.ui.components.ScreenTitle
import app.cliptiffin.ui.theme.Spacing

/** S-09. Only the version, which tells which build is on the phone, until step P9.3. */
@Composable
fun SettingsScreen(padding: PaddingValues, version: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
        ScreenTitle(stringResource(R.string.nav_settings), Modifier.padding(start = Spacing.sheetEdge, top = Spacing.item))
        Text(
            stringResource(R.string.set_app_version, version),
            Modifier.padding(horizontal = Spacing.sheetEdge, vertical = Spacing.section),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
