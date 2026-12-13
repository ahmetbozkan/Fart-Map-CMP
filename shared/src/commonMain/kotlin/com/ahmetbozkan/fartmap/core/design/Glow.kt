package com.ahmetbozkan.fartmap.core.design

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Glow tokens (DesignSpecification.md §3 "Glow"). */
object Glow {
    /** Selected chips, avatars, reactions, the user's own marker. */
    val sm: Dp = 12.dp

    /** The primary CTA and the 💨 button. */
    val md: Dp = 22.dp

    /** Default glow opacity. */
    const val ALPHA: Float = 0.5f
}

/**
 * Fades an element that may glow. A plain `alpha` below 1 draws into an off-screen buffer the size of the element,
 * which cuts its glow off into a square (owner test: a square around the 💨 button). This fades each draw instead, so
 * the glow keeps its soft edge.
 */
fun Modifier.glowSafeAlpha(alpha: Float): Modifier = graphicsLayer {
    this.alpha = alpha
    compositingStrategy = CompositingStrategy.ModulateAlpha
}

/**
 * The Neon Gas glow: a blurred [color] shadow behind [shape]. Only key accents glow (ADR-0030): the primary CTA and
 * 💨 button, selected states, the user's own marker and success moments. Everything else stays flat. Apply it before
 * the element's background so the glow sits behind it.
 */
fun Modifier.neonGlow(
    color: Color,
    shape: Shape,
    radius: Dp = Glow.md,
    alpha: Float = Glow.ALPHA,
): Modifier = dropShadow(shape, Shadow(radius = radius, color = color, alpha = alpha))
