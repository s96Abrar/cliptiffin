package app.cliptiffin.ui.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.ui.components.ClipSheet
import app.cliptiffin.ui.components.InkButton
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.SheetBody
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** The actions of S-12. The sheet itself starts no other screen: the screen that opens it does. */
@Immutable
class TextHelpActions(
    val onSetUp: () -> Unit = {}, val onPasteText: (() -> Unit)? = null, val onOpenGroq: () -> Unit = {}, val onTerms: () -> Unit = {},
    val onPasteCode: () -> Unit = {}, val onAgree: () -> Unit = {}, val onClose: () -> Unit = {},
)

/** S-12: how a text is got from Groq, steps A and B. */
@Composable
fun TextHelpSheet(state: ServiceUiState, fromSettings: Boolean, actions: TextHelpActions) {
    ClipSheet(actions.onClose) { TextHelpBody(state, fromSettings, actions) }
}

@Composable
internal fun TextHelpBody(state: ServiceUiState, fromSettings: Boolean, actions: TextHelpActions) {
    when (state) {
        ServiceUiState.Explain -> Explain(actions)
        is ServiceUiState.EnterKey -> EnterKey(state, fromSettings, actions)
        ServiceUiState.Done -> Unit
    }
}

@Composable
private fun Explain(actions: TextHelpActions) {
    SheetBody(
        stringResource(R.string.help_a_title),
        buttons = {
            MainButton(stringResource(R.string.help_a_setup), actions.onSetUp)
            actions.onPasteText?.let { TonalButton(stringResource(R.string.help_a_paste), it, Modifier.fillMaxWidth(), large = true) }
            PlainButton(stringResource(R.string.action_not_now), actions.onClose)
        },
        manyButtons = true,
    ) {
        // The two kinds of source, and an arrow from the sound to the text. Read as the sentence below, not as pictures.
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.large).clearAndSetSemantics {}, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Tile(R.drawable.ic_graphic_eq)
            Icon(
                painterResource(R.drawable.ic_arrow_back),
                null,
                // The arrow points forward in both directions: the base picture points back, and it mirrors itself in right-to-left.
                Modifier.padding(horizontal = Spacing.small).size(Sizes.icon).graphicsLayer { scaleX = -1f },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Tile(R.drawable.ic_notes)
        }
        Text(stringResource(R.string.help_a_body), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Tile(icon: Int) {
    Box(Modifier.size(Sizes.textTile).background(MaterialTheme.colorScheme.surfaceContainerHigh, Corners.full), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EnterKey(state: ServiceUiState.EnterKey, fromSettings: Boolean, actions: TextHelpActions) {
    // The field shows only the shape and the last four characters: the code is never in a state or a screen.
    val shown = if (state.ending.isEmpty()) "" else "gsk_" + "•".repeat(MASKED) + state.ending
    val checking = state.check == KeyCheck.CHECKING
    val works = state.check == KeyCheck.WORKS
    val error = when (state.check) {
        KeyCheck.WRONG_FORMAT -> stringResource(R.string.help_b_bad_format)
        KeyCheck.REJECTED -> stringResource(R.string.help_b_rejected)
        KeyCheck.NOT_REACHED -> stringResource(R.string.help_b_offline)
        else -> null
    }
    // Once the code is on the clipboard, the next step is the paste, and Groq's page is no longer the main thing.
    val pasteNext = state.opened && state.clipboardHasText && !checking && !works
    val openTonal = checking || works || (state.opened && state.clipboardHasText)

    SheetBody(stringResource(R.string.help_b_title)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.item)) {
            StepRow(1, AnnotatedString(stringResource(R.string.help_b_step1))) {
                val open = stringResource(R.string.help_b_open)
                if (openTonal) TonalButton(open, actions.onOpenGroq, Modifier.padding(top = Spacing.small), icon = R.drawable.ic_open_in_new)
                else InkButton(open, actions.onOpenGroq, Modifier.padding(top = Spacing.small), icon = R.drawable.ic_open_in_new)
            }
            StepRow(2, AnnotatedString.fromHtml(stringResource(R.string.help_b_step2)))
            StepRow(3, AnnotatedString.fromHtml(stringResource(R.string.help_b_step3)))
        }
        Spacer(Modifier.height(Spacing.large))
        OutlinedTextField(
            value = shown,
            onValueChange = {},
            modifier = Modifier.fillMaxWidth(),
            readOnly = true,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge,
            label = { Text(stringResource(R.string.help_b_label)) },
            trailingIcon = {
                val paste = stringResource(R.string.action_paste)
                if (pasteNext) InkButton(paste, actions.onPasteCode, Modifier.padding(end = Spacing.inset), enabled = !checking)
                else PlainButton(paste, actions.onPasteCode, Modifier.padding(end = Spacing.inset), enabled = !checking)
            },
            supportingText = {
                when {
                    checking -> Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                        LoadingIndicator(Modifier.size(Sizes.iconMedium).padding(end = Spacing.inset), color = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.help_b_checking))
                    }
                    works -> Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_check_circle_filled), null, Modifier.size(Sizes.iconMedium).padding(end = Spacing.inset), tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.help_b_works))
                    }
                    error != null -> Text(error, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            },
            isError = error != null,
            shape = MaterialTheme.shapes.large,
            colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = MaterialTheme.colorScheme.outline),
        )
        Text(stringResource(R.string.help_b_consent), Modifier.padding(top = Spacing.large), style = MaterialTheme.typography.bodyMedium)
        PlainButton(stringResource(R.string.help_b_terms), actions.onTerms, flushStart = true)
        // Directly under the consent and the terms: the one tap that agrees.
        MainButton(
            stringResource(if (fromSettings) R.string.help_b_agree_settings else R.string.help_b_agree_get),
            actions.onAgree,
            Modifier.padding(top = Spacing.small),
            enabled = works,
        )
    }
}

@Composable
private fun StepRow(number: Int, text: AnnotatedString, below: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.size(Sizes.stepNumber).background(MaterialTheme.colorScheme.secondaryContainer, Corners.full), contentAlignment = Alignment.Center) {
            Text(number.toString(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer, textAlign = TextAlign.Center)
        }
        Column(Modifier.padding(start = Spacing.item).fillMaxWidth()) {
            Text(text, style = MaterialTheme.typography.bodyLarge)
            below()
        }
    }
}

private const val MASKED = 12
