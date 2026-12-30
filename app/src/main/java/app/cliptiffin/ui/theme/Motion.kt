package app.cliptiffin.ui.theme

import android.animation.ValueAnimator
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.staticCompositionLocalOf

// Design brief section 6.1.

/** True when the phone's animations are off. Components then change at once. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** Off in the phone's accessibility settings or developer options. No binder call, so it is cheap. */
internal fun phoneWantsReducedMotion(): Boolean = !ValueAnimator.areAnimatorsEnabled()

internal val FullMotion: MotionScheme = MotionScheme.expressive()

/** Every spec jumps to the end, so Material's own components stand still too. */
internal object ReducedMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = snap()
    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = snap()
}

/** Durations in milliseconds. */
object Durations {
    const val FADE_IN = 150
    const val FADE_OUT = 90
    const val PICTURE = 250
    const val TAB = 120
    const val DETAILS_ARRIVE = 200
    const val CHECK = 250
    const val STORED_COLOUR = 150
    const val CONTROLS_IN = 120
    const val CONTROLS_OUT = 200
    const val CONTROLS_HIDE_AFTER = 3_000L
    const val SKELETON_AFTER = 300L
}
