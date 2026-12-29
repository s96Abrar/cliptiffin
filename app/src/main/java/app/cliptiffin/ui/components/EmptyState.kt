package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** Nothing to show here, and what to do about it. [actions] holds at most two buttons, one under the other. */
@Composable
fun EmptyState(title: String, modifier: Modifier = Modifier, body: String? = null, edge: Dp = Spacing.sheetEdge, actions: @Composable (ColumnScope.() -> Unit)? = null) {
    Column(modifier.widthIn(max = Sizes.maxContent).fillMaxWidth().padding(horizontal = edge, vertical = Spacing.section)) {
        Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (body != null) {
                Text(body, Modifier.padding(top = Spacing.small), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (actions != null) {
            Column(Modifier.fillMaxWidth().padding(top = Spacing.section), verticalArrangement = Arrangement.spacedBy(Spacing.small), content = actions)
        }
    }
}
