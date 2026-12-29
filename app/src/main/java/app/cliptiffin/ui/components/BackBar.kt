package app.cliptiffin.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.cliptiffin.R
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing

/** The arrow that leads back, at the top of a pushed screen. */
@Composable
fun BackBar(onBack: () -> Unit) {
    // The screens that use it are inset by the screen's edge. The arrow stands where it does in the reader and on the clip page.
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.readerBar).offset(x = Spacing.inset - Spacing.screenEdge),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ClipIconButton(R.drawable.ic_arrow_back, stringResource(R.string.a11y_back), onBack)
    }
}
