package com.ahmetbozkan.fartmap.core.design

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Motion tokens (ADR-0030, DesignSpecification.md §12): snappy 150–250 ms transitions, a springy overshoot on taps
 * and one celebration burst on logging and reacting. When the OS asks for reduced motion ([FartMap.reducedMotion]),
 * overshoot, bursts, glow pulses and ripples are off and transitions snap.
 */
object Motion {
    const val TAP_MS: Int = 150
    const val ENTER_MS: Int = 200
    const val SCREEN_MS: Int = 250
    const val SHEET_MS: Int = 250

    /** One breath of the 💨 button's glow pulse. */
    const val GLOW_PULSE_MS: Int = 2400

    /** One ripple ring around the 💨 button. */
    const val RIPPLE_MS: Int = 2200

    /** Idle time on the map before the "Pressure building?" bubble (at most once per session, ADR-0031). */
    val idleNudgeDelay: Duration = 20.seconds

    /** Tap feedback: a slight overshoot. */
    fun <T> tapSpring(): FiniteAnimationSpec<T> =
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)

    /** Enter/exit and screen transitions. */
    fun <T> standard(durationMs: Int = ENTER_MS): FiniteAnimationSpec<T> =
        tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
}

/** Press feedback tokens: ripple strength (the ripple color comes from the theme) and the press shrink. */
object Press {
    /** Ripple opacity on press, focus and drag: about twice Material's default, so it reads on near-black. */
    const val RIPPLE_ALPHA: Float = 0.24f
    const val HOVER_ALPHA: Float = 0.12f

    /** Buttons and the 💨 action shrink to this while pressed (not under reduced motion). */
    const val SCALE: Float = 0.94f
}

/** True when the OS asks for reduced motion. Provided by [FartMapTheme]. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** The OS reduced-motion setting: Android animator scale 0, iOS "Reduce Motion". */
@Composable
internal expect fun systemReducedMotion(): Boolean

/** [spec], or an instant change when reduced motion is on. */
@Composable
fun <T> motionAware(spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> =
    if (LocalReducedMotion.current) snap() else spec
