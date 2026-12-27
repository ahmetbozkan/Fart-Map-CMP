package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Motion
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The just-logged marker falling onto the map (`10-log-fart/screens/logged-confirmation.md` decision 1, mockup frame
 * 1). Drawn centred on its point, like every marker: the avatar in its flavor ring drops in with an overshoot, a puff
 * ring bursts on landing with a light haptic, then [onLand] hands over to the real marker. Under reduced motion the
 * marker only fades in, with no puff. Not focusable: the card that follows carries the announcement.
 */
@Composable
fun MarkerDrop(
    avatar: AvatarArt,
    flavorStep: Int,
    pending: Boolean,
    onLand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = FartMap.reducedMotion
    val haptics = LocalHapticFeedback.current
    val currentOnLanded by rememberUpdatedState(onLand)
    val fallPx = with(LocalDensity.current) { DropHeight.toPx() }
    val fall = remember { Animatable(if (reduced) 0f else 1f) }
    val alpha = remember { Animatable(if (reduced) 0f else 1f) }
    val puff = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reduced) {
            alpha.animateTo(1f, tween(Motion.ENTER_MS))
        } else {
            fall.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            launch { puff.animateTo(1f, tween(PUFF_MS)) }.join()
        }
        currentOnLanded()
    }
    val ringColor = MaterialTheme.colorScheme.primary
    Box(modifier = modifier.size(PuffSize), contentAlignment = Alignment.Center) {
        if (!reduced) {
            Canvas(modifier = Modifier.size(PuffSize)) {
                val t = puff.value
                if (t <= 0f || t >= 1f) return@Canvas
                val fade = 1f - t
                val maxRadius = size.minDimension / 2
                drawCircle(ringColor.copy(alpha = PUFF_ALPHA * fade), radius = maxRadius * (RING_START + RING_GROW * t))
                repeat(PARTICLES) { i ->
                    val angle = (2 * PI * i / PARTICLES) - PI / 2
                    val distance = maxRadius * (PARTICLE_START + PARTICLE_GROW * t)
                    drawCircle(
                        ringColor.copy(alpha = PARTICLE_ALPHA * fade),
                        radius = maxRadius * PARTICLE_RADIUS,
                        center = center + Offset((cos(angle) * distance).toFloat(), (sin(angle) * distance).toFloat()),
                    )
                }
            }
        }
        FartMarker(
            content = avatar,
            flavorStep = flavorStep,
            contentDescription = "",
            mine = true,
            pending = pending,
            modifier = Modifier.graphicsLayer {
                translationY = -fallPx * fall.value
                this.alpha = alpha.value
            },
        )
    }
}

private val DropHeight = 220.dp
private val PuffSize = 140.dp
private const val PUFF_MS = 450
private const val PUFF_ALPHA = 0.35f
private const val RING_START = 0.3f
private const val RING_GROW = 0.7f
private const val PARTICLES = 6
private const val PARTICLE_ALPHA = 0.5f
private const val PARTICLE_START = 0.35f
private const val PARTICLE_GROW = 0.55f
private const val PARTICLE_RADIUS = 0.07f

@Preview
@Composable
private fun MarkerDropPreview() = FartMapTheme {
    MarkerDrop(
        avatar = avatarArt("avatar_free_bean"),
        flavorStep = 3,
        pending = false,
        onLand = {},
    )
}

@Preview
@Composable
private fun MarkerDropPendingPreview() = FartMapTheme {
    MarkerDrop(
        avatar = avatarArt("avatar_free_bean"),
        flavorStep = 3,
        pending = true,
        onLand = {},
    )
}
