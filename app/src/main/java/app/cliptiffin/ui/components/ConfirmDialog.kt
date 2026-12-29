package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.ui.theme.Spacing

/**
 * Asks before something that can't simply be undone (design brief section 8.11). Cancel comes first.
 * [danger] is true for every button that removes something. [extra] adds a field or a second button under the text.
 */
@Composable
fun ConfirmDialog(
    title: String,
    body: String?,
    confirm: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    danger: Boolean = false,
    enabled: Boolean = true,
    extra: @Composable (ColumnScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { PlainButton(confirm, onConfirm, danger = danger, enabled = enabled) },
        modifier = modifier,
        dismissButton = { PlainButton(stringResource(R.string.action_cancel), onCancel) },
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
                if (extra != null) Column(Modifier.padding(top = Spacing.item), content = extra)
            }
        },
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = colors.surfaceContainerHigh,
        titleContentColor = colors.onSurface,
        textContentColor = colors.onSurfaceVariant,
    )
}
