package app.cliptiffin.ui.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import app.cliptiffin.R
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/**
 * "Delete everything" (S-09). The first line of the table that fits is the dialog: while it works there is nothing to
 * press; with files left there are two buttons; otherwise the question with the word to type. [asking] is kept by the
 * screen, which also clears it once the work has begun.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DeleteEverythingDialog(
    asking: Boolean,
    wipe: WipeUiState,
    onExport: () -> Unit,
    onDelete: (evenIfFilesRemain: Boolean) -> Unit,
    onClose: () -> Unit,
) {
    when {
        wipe == WipeUiState.Working -> AlertDialog(
            // Nothing closes it: Android ends the app once the files are gone.
            onDismissRequest = {},
            confirmButton = {},
            title = { Text(stringResource(R.string.dlg_wipe_working), style = MaterialTheme.typography.titleLarge) },
            text = { LoadingIndicator(Modifier.size(Sizes.touchTarget), color = MaterialTheme.colorScheme.primary) },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        )
        wipe is WipeUiState.FilesRemain -> AlertDialog(
            onDismissRequest = onClose,
            dismissButton = { PlainButton(stringResource(R.string.action_try_again), { onDelete(false) }) },
            confirmButton = { PlainButton(stringResource(R.string.dlg_wipe_rest_go), { onDelete(true) }, danger = true) },
            title = { Text(stringResource(R.string.dlg_wipe_rest_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    pluralStringResource(R.plurals.dlg_wipe_rest_body, wipe.count, wipe.count),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            shape = MaterialTheme.shapes.extraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        asking -> ClipSheet(onClose) { AskWordBody(onExport, { onDelete(false) }, onClose) }
    }
}

/**
 * The question with the word to type. Only the red button deletes, and only once the word is there. A sheet, as everywhere
 * in the app where something is typed: it stays above the keyboard, and its buttons stay in view when the text is large.
 */
@Composable
internal fun AskWordBody(onExport: () -> Unit, onDelete: () -> Unit, onClose: () -> Unit, typedAtStart: String = "") {
    val word = stringResource(R.string.dlg_wipe_word)
    var typed by rememberSaveable { mutableStateOf(typedAtStart) }
    SheetBody(stringResource(R.string.dlg_wipe_title), buttons = {
        // The word has to be exact, capitals included; spaces at its ends don't count.
        MainButton(stringResource(R.string.dlg_wipe_button), onDelete, enabled = typed.trim() == word, danger = true)
        PlainButton(stringResource(R.string.action_cancel), onClose, Modifier.fillMaxWidth())
    }) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Text(stringResource(R.string.dlg_wipe_body), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.dlg_wipe_stays), Modifier.padding(top = Spacing.item), color = quiet, style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.dlg_wipe_note), Modifier.padding(top = Spacing.item), color = quiet, style = MaterialTheme.typography.bodyMedium)
        TonalButton(stringResource(R.string.dlg_wipe_export), onExport, Modifier.padding(top = Spacing.large).fillMaxWidth())
        OutlinedTextField(
            typed,
            { typed = it },
            Modifier.fillMaxWidth().padding(top = Spacing.item),
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.dlg_wipe_field, word)) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            singleLine = true,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
    }
}
