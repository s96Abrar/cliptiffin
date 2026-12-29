package app.cliptiffin.ui.nav

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import app.cliptiffin.ui.theme.LocalReducedMotion

/** Set by AppNav for every screen. Null in previews and component tests, where nothing is shared. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal val LocalSharedScreens = staticCompositionLocalOf<Pair<SharedTransitionScope, AnimatedVisibilityScope>?> { null }

/**
 * The clip's picture grows from its row into the clip screen and back, also while the owner drags the back
 * gesture. Put it on both pictures, before the modifier that rounds the corners: a clip given to the transition
 * itself runs one frame late and cuts off an edge while the picture moves.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPicture(clipId: Long): Modifier {
    val scopes = LocalSharedScreens.current
    if (scopes == null || LocalReducedMotion.current) return this
    val spec = MaterialTheme.motionScheme.defaultSpatialSpec<Rect>()
    return with(scopes.first) {
        this@sharedPicture.sharedElement(
            sharedContentState = rememberSharedContentState("thumb-$clipId"),
            animatedVisibilityScope = scopes.second,
            boundsTransform = { _, _ -> spec },
        )
    }
}
