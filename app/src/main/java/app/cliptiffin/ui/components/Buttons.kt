package app.cliptiffin.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors

/** The one main action of a screen. [stored] turns it yellow: only for playing the copy on this phone. */
@Composable
fun MainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, stored: Boolean = false, enabled: Boolean = true, danger: Boolean = false) {
    val clip = MaterialTheme.clipColors
    val colors = MaterialTheme.colorScheme
    ClipButton(
        text = text,
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        icon = icon,
        enabled = enabled,
        minHeight = Sizes.mainButton,
        style = MaterialTheme.typography.titleMedium,
        colors = when {
            danger -> buttonColors(colors.error, colors.onError)
            stored -> buttonColors(clip.stored, clip.onStored)
            else -> buttonColors(colors.primary, colors.onPrimary)
        },
    )
}

/** The main colour at the height of a second button, for a pair side by side in a card or a dialog. */
@Composable
fun InkButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    ClipButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        minHeight = Sizes.button,
        style = MaterialTheme.typography.labelLarge,
        colors = buttonColors(colors.primary, colors.onPrimary),
    )
}

/** A second choice. [large] makes it as tall as a main button it stands under. */
@Composable
fun TonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, large: Boolean = false, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    ClipButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        minHeight = if (large) Sizes.mainButton else Sizes.button,
        style = if (large) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
        colors = buttonColors(colors.secondaryContainer, colors.onSecondaryContainer),
    )
}

/** Inside list items: 40 dp to look at, 48 dp to touch. */
@Composable
fun SmallTonalButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    ClipButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        minHeight = Sizes.smallButton,
        sidePadding = 18.dp,
        style = MaterialTheme.typography.titleSmall,
        colors = buttonColors(colors.secondaryContainer, colors.onSecondaryContainer),
    )
}

/**
 * The brief's TextButton: words without a container. [danger] is for the button that removes something.
 * [flushStart]: its words begin on the edge of the text above it, and it is touched as far as before.
 */
@Composable
fun PlainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, danger: Boolean = false, enabled: Boolean = true, flushStart: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    ClipButton(
        text = text,
        onClick = onClick,
        // Moved, not narrowed: the pill that shows the press keeps its room around the words.
        modifier = if (flushStart) modifier.offset(x = -PLAIN_SIDE) else modifier,
        icon = icon,
        enabled = enabled,
        minHeight = Sizes.button,
        sidePadding = PLAIN_SIDE,
        style = MaterialTheme.typography.labelLarge,
        colors = buttonColors(Color.Transparent, if (danger) colors.error else colors.onSurface, disabledContainer = Color.Transparent),
    )
}

/** Removes files. Always asks first. */
@Composable
fun RemoveButton(text: String, support: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().heightIn(min = Sizes.removeButton),
        enabled = enabled,
        shape = MaterialTheme.shapes.largeIncreased,
        colors = buttonColors(colors.errorContainer, colors.onErrorContainer),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(painterResource(R.drawable.ic_delete), null, Modifier.size(Sizes.icon))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = MaterialTheme.typography.titleMedium)
            Text(support, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** An icon alone. 48 dp to touch. [description] is what TalkBack says. */
@Composable
fun ClipIconButton(@DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    IconButton(onClick, modifier.size(Sizes.touchTarget), enabled) { Icon(painterResource(icon), description, Modifier.size(Sizes.icon)) }
}

private val PLAIN_SIDE = 16.dp

@Composable
private fun ClipButton(
    text: String,
    onClick: () -> Unit,
    minHeight: Dp,
    style: TextStyle,
    colors: ButtonColors,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    sidePadding: Dp = 24.dp,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = minHeight),
        enabled = enabled,
        shape = Corners.full,
        colors = colors,
        elevation = null,
        contentPadding = PaddingValues(horizontal = sidePadding, vertical = 8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(Sizes.iconMedium))
            Text(text, Modifier.weight(1f, fill = false), style = style, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun buttonColors(container: Color, content: Color, disabledContainer: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)) =
    ButtonDefaults.buttonColors(
        containerColor = container,
        contentColor = content,
        disabledContainerColor = disabledContainer,
        disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    )
