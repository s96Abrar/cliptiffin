package app.cliptiffin.ui.clip

import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import app.cliptiffin.R
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody

/** [current] is what the clip is called now. [onName] gets null for the site's own title. */
@Composable
fun RenameSheet(current: String, onName: (String?) -> Unit, onClose: () -> Unit) {
    ClipSheet(onClose) { RenameBody(current) { onName(it); onClose() } }
}

@Composable
internal fun RenameBody(current: String, onName: (String?) -> Unit) {
    var name by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(current, TextRange(0, current.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val save = { if (name.text.isNotBlank()) onName(name.text) }
    SheetBody(stringResource(R.string.rename_title), buttons = {
        MainButton(stringResource(R.string.save_name_button), save, enabled = name.text.isNotBlank())
        if (current.isNotEmpty()) PlainButton(stringResource(R.string.rename_original), { onName(null) }, Modifier.fillMaxWidth())
    }) {
        OutlinedTextField(
            name,
            { name = it.copy(text = it.text.replace('\n', ' ').take(MOST_NAME)) },
            Modifier.fillMaxWidth().focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.save_name_label)) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { save() },
            maxLines = 4,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
    }
}

private const val MOST_NAME = 200
