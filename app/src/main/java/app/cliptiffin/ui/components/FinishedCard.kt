package app.cliptiffin.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Spacing

/** A quiet question in a list: a title, a line and two answers. Used for "Finished watching?" and the clean-up offer. */
@Composable
fun QuestionCard(
    title: String,
    body: String,
    yes: String,
    no: String,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier,
    announcement: String? = null,
    bodyLines: Int = Int.MAX_VALUE,
    yesIcon: Int? = null,
    picture: PictureUi? = null,
) {
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.largeIncreased)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (picture != null) ClipPicture(picture, Modifier.size(48.dp), showLength = false, showDisc = false, showPlayed = false)
            Column(
                Modifier.weight(1f).semantics(mergeDescendants = true) {
                    // Only when given: a description stands in for the words, and the body would not be read.
                    if (announcement != null) contentDescription = announcement
                    liveRegion = LiveRegionMode.Polite
                },
            ) {
                Text(title, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                Text(body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = if (LargeText.stacks) Int.MAX_VALUE else bodyLines, overflow = TextOverflow.Ellipsis)
            }
        }
        val yesButton = @Composable { m: Modifier -> InkButton(yes, onYes, m, yesIcon) }
        val noButton = @Composable { m: Modifier -> PlainButton(no, onNo, m) }
        if (LargeText.stacks) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.small)) { yesButton(Modifier.fillMaxWidth()); noButton(Modifier.fillMaxWidth()) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.small)) { yesButton(Modifier.weight(1f)); noButton(Modifier.weight(1f)) }
        }
    }
}

/** Asked after coming back from the other app. */
@Composable
fun FinishedCard(title: String, picture: PictureUi, onWatched: () -> Unit, onNotYet: () -> Unit, modifier: Modifier = Modifier) {
    QuestionCard(
        title = stringResource(R.string.finished_title),
        body = title,
        yes = stringResource(R.string.finished_yes),
        no = stringResource(R.string.finished_no),
        onYes = onWatched,
        onNo = onNotYet,
        modifier = modifier,
        announcement = stringResource(R.string.a11y_finished, title),
        bodyLines = 1,
        yesIcon = R.drawable.ic_check,
        picture = picture,
    )
}
