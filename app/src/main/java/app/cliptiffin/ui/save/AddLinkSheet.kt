package app.cliptiffin.ui.save

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.cliptiffin.R
import app.cliptiffin.core.ErrorCode
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.errorBody
import app.cliptiffin.ui.theme.errorTitle

/** S-13. The clipboard is looked at only when Paste is tapped. */
@Composable
fun AddLinkSheet(state: SaveUiState, onSave: (String) -> Unit, onEdit: () -> Unit, actions: SaveActions) {
    ClipSheet(actions.onClose) { AddLinkBody(state, onSave, onEdit, actions) }
}

@Composable
internal fun AddLinkBody(state: SaveUiState, onSave: (String) -> Unit, onEdit: () -> Unit, actions: SaveActions) {
    val haptics = LocalHapticFeedback.current
    var naming by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state is SaveUiState.Done, state is SaveUiState.Rejected) {
        if (state is SaveUiState.Done) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        if (state is SaveUiState.Rejected) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }
    if (state is SaveUiState.Done) {
        Column(Modifier.imePadding()) { SaveContent(state, naming, { naming = it }, actions) }
        return
    }

    val context = LocalContext.current
    var text by rememberSaveable { mutableStateOf("") }
    var blank by rememberSaveable { mutableStateOf(false) }
    val change = { new: String ->
        text = new.take(SaveViewModel.MOST_TEXT)
        blank = false
        onEdit()
    }
    val save = { if (text.isBlank()) blank = true else onSave(text) }
    val error = when {
        blank -> stringResource(R.string.add_empty)
        state is SaveUiState.Rejected -> refusal(state.code)
        else -> null
    }
    SheetBody(stringResource(R.string.add_title), buttons = { MainButton(stringResource(R.string.action_save), save) }) {
        OutlinedTextField(
            text,
            change,
            Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.add_label)) },
            trailingIcon = {
                PlainButton(stringResource(R.string.action_paste), { pastedText(context)?.let(change) }, Modifier.padding(end = Spacing.inset))
            },
            supportingText = error?.let { { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
            isError = error != null,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { save() },
            maxLines = 4,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
    }
}

@Composable
private fun refusal(code: ErrorCode): String {
    val site = stringResource(R.string.app_name)
    val (title, body) = if (code == ErrorCode.UNKNOWN) {
        stringResource(R.string.save_failed_title) to stringResource(R.string.save_failed_body)
    } else {
        errorTitle(code, site) to errorBody(code, site)
    }
    return listOfNotNull(title, body).joinToString(". ")
}

/** Plain text only: anything else on the clipboard could make another app hand out a file. */
internal fun pastedText(context: Context, most: Int = SaveViewModel.MOST_TEXT): String? =
    context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.take(most)?.toString()
