package app.cliptiffin.ui.transcript

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLength
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.cliptiffin.R
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.ConfirmDialog
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import kotlinx.coroutines.flow.drop

/** Part of the field's height: at most this share of the window, then it scrolls inside. */
private const val ADD_TEXT_SHARE = 0.4f

/** "Add text" in S-12. The field is a [TextFieldState]: what is pasted is never kept in a saved instance. */
@Composable
fun AddTextSheet(
    field: TextFieldState,
    state: AddTextUiState,
    onPaste: () -> Unit,
    onPick: () -> Unit,
    onSave: () -> Unit,
    onEdited: () -> Unit,
    onReplace: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    ClipSheet(onClose) { AddTextBody(field, state, onPaste, onPick, onSave, onEdited, onReplace) }
}

@Composable
internal fun AddTextBody(
    field: TextFieldState,
    state: AddTextUiState,
    onPaste: () -> Unit,
    onPick: () -> Unit,
    onSave: () -> Unit,
    onEdited: () -> Unit,
    onReplace: (Boolean) -> Unit,
) {
    LaunchedEffect(field) {
        // Any change clears the message about the last try. The first value is the text that was there at the start.
        snapshotFlow { field.text.length }.drop(1).collect { onEdited() }
    }
    val window = LocalWindowInfo.current.containerSize.height
    val density = LocalDensity.current
    val tallest: Dp = with(density) { (window * ADD_TEXT_SHARE).toDp() }
    val problem = state.problem
    val error = when (problem) {
        AddTextProblem.EMPTY -> stringResource(R.string.addtext_empty)
        AddTextProblem.BAD_FILE -> stringResource(R.string.err_bad_file_title) + ". " + stringResource(R.string.err_bad_file_body)
        null -> null
    }

    SheetBody(
        stringResource(R.string.addtext_title),
        buttons = {
            MainButton(stringResource(R.string.addtext_save), onSave, enabled = !state.reading)
            TonalButton(stringResource(R.string.addtext_pick), onPick, Modifier.fillMaxWidth(), icon = R.drawable.ic_file_open, large = true)
        },
    ) {
        Text(stringResource(R.string.addtext_body), Modifier.padding(bottom = Spacing.item), style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            state = field,
            modifier = Modifier.fillMaxWidth().heightIn(min = Sizes.addTextMin, max = tallest),
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.addtext_label)) },
            trailingIcon = { PlainButton(stringResource(R.string.action_paste), onPaste, Modifier.padding(end = Spacing.inset)) },
            supportingText = error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            isError = error != null,
            inputTransformation = InputTransformation.maxLength(AddTextViewModel.MOST_TYPED),
            lineLimits = TextFieldLineLimits.MultiLine(),
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
    }

    if (state.askReplace) {
        ConfirmDialog(
            title = stringResource(R.string.dlg_replace_text_title),
            body = stringResource(R.string.dlg_replace_text_body),
            confirm = stringResource(R.string.dlg_replace_text_button),
            onConfirm = { onReplace(true) },
            onCancel = { onReplace(false) },
        )
    }
}
