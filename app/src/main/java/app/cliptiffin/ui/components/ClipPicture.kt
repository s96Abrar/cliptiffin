package app.cliptiffin.ui.components

import android.content.Context
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.cliptiffin.R
import app.cliptiffin.core.JobType
import app.cliptiffin.core.Platform
import app.cliptiffin.data.ClipRow
import app.cliptiffin.data.SlotStatus
import app.cliptiffin.ui.theme.Corners
import app.cliptiffin.ui.theme.Durations
import app.cliptiffin.ui.theme.LocalReducedMotion
import app.cliptiffin.ui.theme.Sizes
import app.cliptiffin.ui.theme.clipColors
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import java.io.File

/** The database keeps `thumbs/12-….jpg`, from the app's own folder. Tests give whole paths. */
internal fun pictureFile(context: Context, path: String): File = File(path).let { if (it.isAbsolute) it else File(context.filesDir, path) }

/** What a picture needs from a clip, and nothing that changes while it downloads. */
@Immutable
data class PictureUi(
    val path: String?,
    val platform: Platform,
    val portrait: Boolean,
    val averageColor: Int?,
    val durationMs: Long?,
    /** The video or audio is on this phone. */
    val playable: Boolean,
)

/** The shape of the space for a picture. [OWN]: it was made for this picture. */
enum class PictureFrame { OWN, WIDE, TALL }

/** Takes a site's picture as portrait only when it is really taller than wide. */
val ClipRow.portrait: Boolean get() = (thumbHeight ?: 0) > (thumbWidth ?: 0)

val ClipRow.playable: Boolean get() = slots.any { it.status == SlotStatus.STORED && it.type != JobType.TRANSCRIPT }

fun ClipRow.picture() = PictureUi(thumbPath, platform, portrait, averageColor, durationMs, playable)

/**
 * A clip's picture with its length and play disc. Give the size through [modifier].
 * [frame]: a picture of the other shape is shown whole on a blurred copy of itself instead of being cropped.
 * It has no words for TalkBack; what it belongs to says everything.
 */
@Composable
fun ClipPicture(
    picture: PictureUi,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.medium,
    frame: PictureFrame = PictureFrame.OWN,
    showLength: Boolean = true,
    showDisc: Boolean = true,
    showSite: Boolean = true,
) {
    Box(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clearAndSetSemantics {},
    ) {
        // Stays under the picture until that is drawn, and for good when the file is missing.
        var loaded by remember(picture.path) { mutableStateOf(false) }
        val arrives = remember { picture.path == null }
        if (!loaded) SiteTile(picture.platform, showSite)
        if (picture.path != null) {
            val whole = frame == PictureFrame.WIDE && picture.portrait || frame == PictureFrame.TALL && !picture.portrait
            val context = LocalContext.current
            val file = remember(picture.path) { pictureFile(context, picture.path) }
            // Fades in only when it arrives while the tile is looked at, not on every scroll.
            val shown by animateFloatAsState(if (loaded || !arrives) 1f else 0f, tween(if (LocalReducedMotion.current) 0 else Durations.DETAILS_ARRIVE), label = "picture")
            if (whole && loaded) Backdrop(file, picture.averageColor)
            AsyncImage(
                model = file,
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = shown },
                contentScale = if (whole) ContentScale.Fit else ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = { loaded = false },
            )
        }
        Box(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f), shape))
        if (showDisc && picture.playable) PlayDisc()
        if (showLength && picture.durationMs != null) LengthChip(picture.durationMs)
    }
}

/** A small copy, blurred and darkened. Decoded tiny, so it costs almost nothing in a list. */
@Composable
private fun Backdrop(file: File, averageColor: Int?) {
    val context = LocalContext.current
    val clip = MaterialTheme.clipColors
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        AsyncImage(
            model = remember(file) { ImageRequest.Builder(context).data(file).size(BACKDROP_PIXELS).build() },
            contentDescription = null,
            modifier = Modifier.fillMaxSize().scale(1.25f).blur(14.dp),
            contentScale = ContentScale.Crop,
        )
    } else if (averageColor != null) {
        Box(Modifier.fillMaxSize().background(Color(averageColor)))
    }
    Box(Modifier.fillMaxSize().background(clip.pictureDim))
}

private const val BACKDROP_PIXELS = 64

/** Shown while there is no picture. Never an empty grey box. */
@Composable
private fun BoxScope.SiteTile(platform: Platform, showName: Boolean) {
    Column(
        Modifier.align(Alignment.Center),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val quiet = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(R.drawable.ic_smart_display), null, Modifier.size(Sizes.icon), tint = quiet)
        // A small box cannot hold the name at 200 % text: then only the icon is drawn, and the name stays in the description.
        if (showName) Text(siteName(platform), color = quiet, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BoxScope.PlayDisc() {
    val clip = MaterialTheme.clipColors
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .padding(start = Sizes.pictureInset, bottom = Sizes.pictureInset)
            .size(Sizes.playDisc)
            .background(clip.pictureChip, Corners.full),
        Alignment.Center,
    ) {
        Icon(painterResource(R.drawable.ic_play_arrow_filled), null, Modifier.size(Sizes.iconMedium), tint = clip.onPicture)
    }
}

@Composable
private fun BoxScope.LengthChip(durationMs: Long) {
    val clip = MaterialTheme.clipColors
    Text(
        remember(durationMs) { clockText(durationMs) },
        Modifier
            .align(Alignment.BottomEnd)
            .padding(end = Sizes.pictureInset, bottom = Sizes.pictureInset)
            .background(clip.pictureChip, Corners.lengthChip)
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = clip.onPicture,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
    )
}
