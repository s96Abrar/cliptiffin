package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors

@Composable
fun ClipSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(state, modifier) { data -> ClipSnackbar(data.visuals.message, data.visuals.actionLabel, data::performAction) }
}

/** The action is ink on grey, not yellow: undoing has nothing to do with stored files. */
@Composable
fun ClipSnackbar(message: String, action: String?, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = Sizes.maxContent).fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.inverseSurface,
        contentColor = colors.inverseOnSurface,
    ) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(start = 20.dp, end = if (action == null) 20.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
            if (action != null) {
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = onAction,
                    modifier = Modifier.heightIn(min = Sizes.smallButton),
                    shape = Corners.full,
                    colors = ButtonDefaults.buttonColors(MaterialTheme.clipColors.snackbarAction, colors.inversePrimary),
                    elevation = null,
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) { Text(action, style = MaterialTheme.typography.titleSmall) }
            }
        }
    }
}
