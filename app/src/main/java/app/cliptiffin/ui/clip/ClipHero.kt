package app.cliptiffin.ui.clip

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.cliptiffin.data.ClipRow
import app.cliptiffin.ui.components.ClipPicture
import app.cliptiffin.ui.components.PlaybackProgress
import app.cliptiffin.ui.components.clockText
import app.cliptiffin.ui.components.picture
import app.cliptiffin.ui.components.pictureFile
import app.cliptiffin.ui.components.playedPart
import app.cliptiffin.ui.components.portrait
import app.cliptiffin.ui.nav.sharedPicture
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.Spacing
import app.cliptiffin.ui.theme.clipColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest

/**
 * The picture at the top of S-03, behind the status bar. A landscape picture fills it. A tall one stands whole in
 * front of its own blurred copy. The screen gives the size with [modifier]: it differs when the phone is on its side.
 */
@Composable
internal fun ClipHero(row: ClipRow, label: String, onWatch: () -> Unit, shape: Shape, modifier: Modifier = Modifier) {
    val picture = remember(row) { row.picture() }
    // The picture's colour is there first, and the picture grows into it.
    val color = row.averageColor?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceContainerHigh
    Box(modifier.clip(shape).background(color).clickable(role = Role.Button, onClick = onWatch).semantics { contentDescription = label }) {
        val played = row.playedPart
        if (row.thumbPath != null && row.portrait) {
            Backdrop(row)
            val corner = MaterialTheme.shapes.largeIncreased
            Box(Modifier.align(Alignment.Center).padding(vertical = Spacing.large).fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)) {
                ClipPicture(picture, Modifier.fillMaxSize().sharedPicture(row.id), corner, showLength = false, showDisc = false, showPlayed = false)
                LengthChip(row, Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        } else {
            ClipPicture(picture, Modifier.fillMaxSize().sharedPicture(row.id), shape, showLength = false, showDisc = false, showPlayed = false)
            LengthChip(row, Modifier.align(Alignment.BottomEnd).padding(end = Spacing.large, bottom = if (played == null) Spacing.large else Spacing.section))
        }
        if (row.thumbPath != null) TopShade()
        if (played != null) PlaybackProgress(played, Modifier.align(Alignment.BottomCenter).padding(start = Spacing.large, end = Spacing.large, bottom = 14.dp).clip(Corners.full))
    }
}

/** Decoded tiny and blurred by the phone's graphics chip. Before Android 12 there is no such blur, and the picture's colour stays. */
@Composable
private fun Backdrop(row: ClipRow) {
    val context = LocalContext.current
    val path = row.thumbPath ?: return
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AsyncImage(
            model = remember(path) { ImageRequest.Builder(context).data(pictureFile(context, path)).size(BACKDROP_PIXELS).build() },
            contentDescription = null,
            modifier = Modifier.fillMaxSize().scale(1.3f).blur(24.dp),
            contentScale = ContentScale.Crop,
        )
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.clipColors.pictureDim))
}

/** Keeps the clock and the battery readable on a white picture (design brief section 12). */
@Composable
private fun BoxScope.TopShade() {
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(SHADE).drawBehind {
            drawRect(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
        },
    )
}

@Composable
private fun LengthChip(row: ClipRow, modifier: Modifier) {
    val length = row.durationMs ?: return
    val clip = MaterialTheme.clipColors
    Text(
        remember(length) { clockText(length) },
        modifier.background(clip.pictureChip, Corners.lengthChip).padding(horizontal = 6.dp, vertical = 1.dp).clearAndSetSemantics {},
        color = clip.onPicture,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
    )
}

/** 40 dp to look at, 48 dp to touch, readable on any picture. */
@Composable
internal fun PictureButton(icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val clip = MaterialTheme.clipColors
    Box(modifier.size(Sizes.touchTarget).clip(Corners.full).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }, Alignment.Center) {
        Box(Modifier.size(Sizes.smallButton).background(clip.pictureButton, Corners.full), Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(Sizes.icon), tint = clip.onPicture)
        }
    }
}

private val SHADE = 120.dp
private const val BACKDROP_PIXELS = 96
