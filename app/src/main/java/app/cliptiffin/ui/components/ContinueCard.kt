package app.cliptiffin.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import app.cliptiffin.R
import app.cliptiffin.data.ClipRow
import app.cliptiffin.ui.nav.sharedPicture
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/**
 * A clip that was started. The picture plays the stored copy or opens the other app; the words open the clip.
 * [line] is "Stopped at 7:58" or "Opened in Facebook".
 */
@Composable
fun ContinueCard(row: ClipRow, line: String, onPicture: (Long) -> Unit, onOpen: (Long) -> Unit, modifier: Modifier = Modifier) {
    val title = clipTitle(row)
    val playLabel = if (row.playable) stringResource(R.string.action_play) else stringResource(R.string.action_watch_in, siteName(row.platform))
    val large = LargeText.stacks
    val lines = if (large) 3 else 1
    val pictureLabel = "$playLabel. $title"
    Column(modifier.width(if (large) Sizes.continuePictureLargeText else Sizes.continuePicture)) {
        ClipPicture(
            remember(row) { row.picture() },
            Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .sharedPicture(row.id)
                .clip(MaterialTheme.shapes.large)
                .clickable(role = Role.Button) { onPicture(row.id) }
                .semantics { contentDescription = pictureLabel },
            shape = MaterialTheme.shapes.large,
            landscapeFrame = true,
            showLength = false,
        )
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sizes.touchTarget)
                .clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button) { onOpen(row.id) }
                .padding(top = Spacing.small),
        ) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall, maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}
