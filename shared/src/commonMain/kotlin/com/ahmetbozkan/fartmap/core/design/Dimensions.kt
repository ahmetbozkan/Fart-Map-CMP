package com.ahmetbozkan.fartmap.core.design

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Spacing scale and layout conventions (DesignSpecification.md §5). */
@Immutable
object Spacing {
    val none: Dp = 0.dp
    val xxs: Dp = 2.dp
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 20.dp
    val xxl: Dp = 24.dp
    val xxxl: Dp = 32.dp
    val huge: Dp = 48.dp
    val max: Dp = 64.dp

    val screenEdge: Dp = lg
    val cardPadding: Dp = lg
    val listItemGap: Dp = md
    val sheetPadding: Dp = xxl
    val minTouchTarget: Dp = 48.dp
    val topBarHeight: Dp = 56.dp

    /** The coarse location preview on Log Fart (CREATE-03.1 step 1). */
    val mapThumbnailHeight: Dp = 160.dp
}

/** Avatar sizes (DesignSpecification.md §9.8). */
@Immutable
object AvatarSize {
    val profileHeader: Dp = 64.dp

    /** The avatar circle on a feed card. */
    val card: Dp = 40.dp
}

/** Elevation levels (DesignSpecification.md §7). */
@Immutable
object Elevation {
    val level0: Dp = 0.dp
    val level1: Dp = 1.dp
    val level2: Dp = 2.dp
    val level3: Dp = 4.dp
    val level4: Dp = 8.dp
    val level5: Dp = 12.dp
}

/** Shape scale (DesignSpecification.md §6, Neon Gas radii). Primary buttons and chips use [PillShape]. */
internal val FartMapShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val PillShape = RoundedCornerShape(percent = 50)

/** Bottom sheets: rounded top corners only. */
val SheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

/** Fixed sizes of the core components (ADR-0031 tab bar and 💨 button, the map segmented control). */
@Immutable
object ComponentSize {
    /** The docked 💨 center action. */
    val fab: Dp = 70.dp

    /** How far the 💨 button rises above the tab bar's top edge. */
    val fabDockOffset: Dp = 34.dp

    /** A card in the map's nearby carousel; the next one peeks at the screen edge. */
    val nearbyCardWidth: Dp = 300.dp

    /** Bottom bar height, excluding the system inset. */
    val tabBarHeight: Dp = 64.dp

    /** My / Friends / Global and other segmented controls. */
    val segmentedHeight: Dp = 40.dp

    /** The map's My / Friends / Global tabs (`mockups/map.html`); wide enough that "Friends" never truncates. */
    val mapTabsWidth: Dp = 264.dp

    /** The offline banner under the map tabs. */
    val mapBannerWidth: Dp = 300.dp
}
