package com.ahmetbozkan.fartmap.feature.auth.presentation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Motion

/**
 * The welcome page's drawn map with softly puffing pins (`welcome.md` decision 1): never the real map, no network, no
 * location. It fills its bounds, still under reduced motion, and says nothing to a screen reader. A placeholder until
 * the mascot art exists; all numbers are positions on the [ART] drawing board, not dp.
 */
@Composable
internal fun WelcomePicture(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val flavors = FartMap.flavor
    val shapes = remember { WelcomeShapes() }
    val puffs = PUFF_DELAYS.map { puffState(it) }
    val look = MapLook(
        land = colors.surfaceContainerLow,
        water = colors.tertiaryContainer.copy(alpha = WATER_ALPHA),
        road = colors.surfaceContainerHighest,
        halo = colors.primary.copy(alpha = HALO_ALPHA),
        cloud = colors.onSurface,
        ink = colors.background,
    )
    Canvas(modifier.clipToBounds()) {
        drawRect(look.land)
        val factor = maxOf(size.width / ART.width, size.height / ART.height)
        translate((size.width - ART.width * factor) / 2, (size.height - ART.height * factor) / 2) {
            scale(factor, pivot = Offset.Zero) {
                drawMap(shapes, look)
                PINS.forEach { pin -> drawPin(pin, flavors.forStep(pin.flavor), puffs[pin.rhythm].value, shapes, look) }
            }
        }
        drawRect(Brush.verticalGradient(FADE_FROM to Color.Transparent, 1f to look.ink))
    }
}

private class MapLook(
    val land: Color,
    val water: Color,
    val road: Color,
    val halo: Color,
    val cloud: Color,
    val ink: Color,
)

private class WelcomePin(val x: Float, val y: Float, val radius: Float, val flavor: Int, val rhythm: Int)

private class WelcomeShapes {
    val water = path(
        "M-400 300 C-200 330 -60 290 -10 300 C60 250 90 330 170 290 S300 220 400 270 " +
            "C520 300 640 260 800 290 V820 H-400 Z",
    )
    val roads = path(
        "M-400 150 C-200 90 -90 140 -10 120 C90 90 160 170 400 110 C520 90 640 130 800 100 " +
            "M80 -400 C60 -200 70 -100 80 -10 C110 120 60 220 120 440 V820 M290 -400 V-10 C250 130 320 210 280 430 V820",
    )
    val streets = path("M-400 60 H800 M-400 200 H800 M30 -400 V820 M200 -400 V280 M350 -400 V250")
    val cloud = path(
        "M24 70 C10 70 8 52 20 48 C18 32 36 26 44 34 C50 20 72 22 74 38 C90 38 94 60 80 66 C78 74 66 76 60 72 " +
            "C52 78 34 78 24 70 Z",
    )

    /** The pin's point, its tip at the origin. */
    val tail = path("M-7 -12 L0 0 L7 -12 Z")

    val smile = path("M43 61 Q51 68 60 61")

    private fun path(data: String): Path = PathParser().parsePathString(data).toPath()
}

private fun DrawScope.drawMap(shapes: WelcomeShapes, look: MapLook) {
    drawPath(shapes.water, look.water)
    drawPath(shapes.streets, look.road.copy(alpha = STREET_ALPHA), style = Stroke(width = 3f))
    drawPath(shapes.roads, look.road, style = Stroke(width = 7f))
    drawCircle(look.halo, radius = HALO_RADIUS, center = HALO_CENTER)
}

private fun DrawScope.drawPin(pin: WelcomePin, ring: Color, puff: Float, shapes: WelcomeShapes, look: MapLook) {
    val tip = pin.y + pin.radius + TIP_HEIGHT
    scale(1f + PUFF_GROWTH * puff, pivot = Offset(pin.x, tip)) {
        translate(pin.x, tip) { drawPath(shapes.tail, ring) }
        drawCircle(look.land, pin.radius, Offset(pin.x, pin.y))
        drawCircle(ring, pin.radius, Offset(pin.x, pin.y), style = Stroke(width = 3f))
        val face = pin.radius * FACE_SHARE
        translate(pin.x - face, pin.y - face) {
            scale(face * 2 / FACE_BOARD, pivot = Offset.Zero) { drawFace(shapes, look) }
        }
    }
}

private fun DrawScope.drawFace(shapes: WelcomeShapes, look: MapLook) {
    drawPath(shapes.cloud, look.cloud)
    EYES.forEach { drawOval(look.ink, topLeft = it, size = EYE) }
    drawPath(shapes.smile, look.ink, style = Stroke(width = 3f))
}

/** 0..1 and back, out of step by [delayMs]; a constant 0 under reduced motion. */
@Composable
private fun puffState(delayMs: Int): State<Float> = if (FartMap.reducedMotion) {
    remember { mutableFloatStateOf(0f) }
} else {
    rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.GLOW_PULSE_MS / 2, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
            initialStartOffset = StartOffset(delayMs, StartOffsetType.FastForward),
        ),
    )
}

private val ART = Size(390f, 420f)
private val HALO_CENTER = Offset(205f, 165f)
private const val HALO_RADIUS = 95f
private val EYE = Size(10f, 14f)
private val EYES = listOf(Offset(37f, 43f), Offset(55f, 43f))
private val PUFF_DELAYS = listOf(0, Motion.GLOW_PULSE_MS / 3, Motion.GLOW_PULSE_MS * 2 / 3)

// Kept near the middle: a tall phone crops the sides.
private val PINS = listOf(
    WelcomePin(x = 205f, y = 160f, radius = 36f, flavor = 2, rhythm = 0),
    WelcomePin(x = 84f, y = 118f, radius = 24f, flavor = 1, rhythm = 1),
    WelcomePin(x = 304f, y = 205f, radius = 26f, flavor = 4, rhythm = 2),
    WelcomePin(x = 118f, y = 262f, radius = 21f, flavor = 2, rhythm = 2),
    WelcomePin(x = 298f, y = 86f, radius = 20f, flavor = 5, rhythm = 1),
)
private const val FADE_FROM = 0.6f
private const val WATER_ALPHA = 0.4f
private const val STREET_ALPHA = 0.6f
private const val HALO_ALPHA = 0.07f
private const val PUFF_GROWTH = 0.09f
private const val TIP_HEIGHT = 11f
private const val FACE_SHARE = 0.8f
private const val FACE_BOARD = 100f
