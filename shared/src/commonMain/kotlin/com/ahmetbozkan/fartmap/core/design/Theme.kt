package com.ahmetbozkan.fartmap.core.design

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf

private val LocalSemanticColors = staticCompositionLocalOf { NeonSemanticColors }
private val LocalFlavorColors = staticCompositionLocalOf { NeonFlavorColors }

/** The app theme: Material 3 wired to the Neon Gas tokens. Dark only (ADR-0030); there is no light scheme. */
@Composable
fun FartMapTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSemanticColors provides NeonSemanticColors,
        LocalFlavorColors provides NeonFlavorColors,
        LocalReducedMotion provides systemReducedMotion(),
    ) {
        MaterialTheme(
            colorScheme = FartMapColors,
            typography = FartMapTypography,
            shapes = FartMapShapes,
        ) {
            // Press feedback: a neon ripple, about twice Material's default strength, so taps read on near-black.
            CompositionLocalProvider(LocalRippleConfiguration provides FartMapRipple, content = content)
        }
    }
}

/** The press ripple for every tappable component: primary-tinted, stronger than Material's default. */
private val FartMapRipple = RippleConfiguration(
    color = FartMapColors.primary,
    rippleAlpha = RippleAlpha(
        pressedAlpha = Press.RIPPLE_ALPHA,
        focusedAlpha = Press.RIPPLE_ALPHA,
        draggedAlpha = Press.RIPPLE_ALPHA,
        hoveredAlpha = Press.HOVER_ALPHA,
    ),
)

/** Token access beyond Material: `FartMap.semantic.success`, `FartMap.flavor.forStep(4)`, `FartMap.reducedMotion`. */
object FartMap {
    val semantic: SemanticColors
        @Composable @ReadOnlyComposable
        get() = LocalSemanticColors.current

    val flavor: FlavorColors
        @Composable @ReadOnlyComposable
        get() = LocalFlavorColors.current

    val reducedMotion: Boolean
        @Composable @ReadOnlyComposable
        get() = LocalReducedMotion.current
}
