package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Region bubble sizes: the bubble grows with its count (`mockups/map.html` frame 2). */
enum class BubbleSize {
    Small,
    Medium,
    Large;

    companion object {
        private const val MEDIUM_FROM = 10
        private const val LARGE_FROM = 100

        fun forCount(count: Int): BubbleSize = when {
            count >= LARGE_FROM -> Large
            count >= MEDIUM_FROM -> Medium
            else -> Small
        }
    }
}

/**
 * Marker geometry, shared with the iOS map host (which draws the same look natively in UIKit). [glowPad] is the room
 * a glow needs around a visual when it is rendered into a bitmap marker (Android), so it isn't clipped.
 */
internal object MapMarkerGeometry {
    val marker = 46.dp
    val markerRing = 3.dp

    /** The avatar image: all the room inside the ring. */
    val picture = marker - markerRing * 2
    val cluster = 50.dp
    val clusterRing = 2.dp
    val meDot = 18.dp
    val meHalo = 34.dp
    val meRing = 3.dp
    val regionSmall = 46.dp
    val regionMedium = 64.dp
    val regionLarge = 84.dp
    val regionRing = 2.dp
    val officialTagHeight = 16.dp
    val officialTagGap = 4.dp
    val officialTagCorner = 6.dp
    val star = 14.dp
    val glowPad = 8.dp
    const val GLYPH_SP = 29f
    const val CLUSTER_SP = 16f
    const val TAG_SP = 9f
    const val STAR_SP = 14f
    const val CLUSTER_FILL_ALPHA = 0.18f
    const val REGION_FILL_ALPHA = 0.14f
    const val REGION_RING_ALPHA = 0.7f
    const val PENDING_ALPHA = 0.5f

    fun regionSize(size: BubbleSize): Dp = when (size) {
        BubbleSize.Small -> regionSmall
        BubbleSize.Medium -> regionMedium
        BubbleSize.Large -> regionLarge
    }

    fun regionLabelSp(size: BubbleSize): Float = when (size) {
        BubbleSize.Small -> 14f
        BubbleSize.Medium -> 17f
        BubbleSize.Large -> 21f
    }
}
