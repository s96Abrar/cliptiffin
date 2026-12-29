package app.cliptiffin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Immutable
data class NoticeAction(val label: String, val enabled: Boolean = true, val onClick: () -> Unit)

/** Something didn't work, and what still does. Calm greys, never red (design brief section 7). */
@Composable
fun Notice(title: String, body: String?, actions: List<NoticeAction>, modifier: Modifier = Modifier, extra: String? = null) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.largeIncreased)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = if (actions.isEmpty()) 16.dp else 4.dp),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            if (body != null) Text(body, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            if (extra != null) Text(extra, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (actions.isNotEmpty()) {
            // The words of the first button line up with the text above it.
            FlowRow(Modifier.offset(x = (-16).dp).padding(top = 4.dp)) {
                actions.forEach { PlainButton(it.label, it.onClick, enabled = it.enabled) }
            }
        }
    }
}
