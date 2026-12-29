package app.cliptiffin.ui.firstrun

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.Platform
import app.cliptiffin.ui.components.ListGroup
import app.cliptiffin.ui.components.MainButton
import app.cliptiffin.ui.components.PlainButton
import app.cliptiffin.ui.components.TonalButton
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.LargeText
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors

/**
 * S-10. [installed]: which of the two apps are on this phone. The first one shown is the main button; with none
 * there is Start.
 */
@Composable
fun FirstRunScreen(installed: List<Platform>, onOpen: (Platform) -> Unit, onPaste: () -> Unit, onStart: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = Sizes.maxContent)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = Spacing.sheetEdge),
        ) {
            Spacer(Modifier.height(Spacing.large))
            Logo(52.dp)
            Text(
                stringResource(R.string.first_title),
                Modifier.padding(top = Spacing.item, bottom = Spacing.section).semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            FirstSteps()
            Text(
                AnnotatedString.fromHtml(stringResource(R.string.first_tip)),
                Modifier.padding(top = Spacing.large),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.weight(1f).height(Spacing.section))
            Column(Modifier.fillMaxWidth().padding(top = Spacing.section, bottom = Spacing.large), Arrangement.spacedBy(Spacing.small)) {
                installed.forEachIndexed { index, site ->
                    val text = stringResource(if (site == Platform.YOUTUBE) R.string.first_open_youtube else R.string.first_open_facebook)
                    if (index == 0) MainButton(text, { onOpen(site) }) else TonalButton(text, { onOpen(site) }, Modifier.fillMaxWidth(), large = true)
                }
                if (installed.isEmpty()) MainButton(stringResource(R.string.first_start), onStart)
                PlainButton(stringResource(R.string.first_paste), onPaste, Modifier.fillMaxWidth())
                Text(
                    stringResource(R.string.first_notice),
                    Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The three steps with a drawing of the button to look for. Also in the empty library. */
@Composable
fun FirstSteps(modifier: Modifier = Modifier) {
    ListGroup(modifier) {
        Step(0, stringResource(R.string.first_step1_youtube)) {
            Quiet(R.drawable.ic_favorite)
            Quiet(R.drawable.ic_chat_bubble)
            Hot(R.drawable.ic_share)
        }
        Step(1, stringResource(R.string.first_step2_youtube)) {
            Dot()
            Dot()
            Hot(R.drawable.ic_more_horiz)
        }
        Step(2, stringResource(R.string.first_step3)) {
            Dot()
            Logo(46.dp)
            Dot()
        }
    }
}

@Composable
private fun Step(index: Int, text: String, drawing: @Composable RowScope.() -> Unit) {
    val words = @Composable { m: Modifier ->
        Column(m.semantics(mergeDescendants = true) {}) {
            Text((index + 1).toString(), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(AnnotatedString.fromHtml(text), style = MaterialTheme.typography.bodyLarge)
        }
    }
    val picture = @Composable {
        Row(
            Modifier
                .size(128.dp, 72.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
                .clearAndSetSemantics {},
            Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
            drawing,
        )
    }
    val shape = Corners.connected(index == 0, index == 2, vertical = true, outer = 20.dp, inner = 4.dp)
    val item = Modifier.fillMaxWidth().background(MaterialTheme.clipColors.raised, shape).padding(14.dp)
    if (LargeText.stacks) {
        Column(item, Arrangement.spacedBy(Spacing.item)) { picture(); words(Modifier) }
    } else {
        Row(item, Arrangement.spacedBy(Spacing.large), Alignment.CenterVertically) { picture(); words(Modifier.weight(1f)) }
    }
}

@Composable
private fun Quiet(icon: Int) = Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = MaterialTheme.colorScheme.onSurface)

@Composable
private fun Dot() = Box(Modifier.size(22.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, Corners.full))

@Composable
private fun Hot(icon: Int) {
    Box(Modifier.size(38.dp).background(MaterialTheme.colorScheme.primary, Corners.full), Alignment.Center) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.iconMedium), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/** The app's icon as the phone shows it. The drawing has the wide empty edge Android asks for, so it is enlarged. */
@Composable
private fun Logo(size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(MaterialTheme.shapes.large).background(colorResource(R.color.launcher_background)), Alignment.Center) {
        Icon(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(size).scale(1.5f), tint = Color.Unspecified)
    }
}
