package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ahmetbozkan.fartmap.core.design.components.BubbleSize
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import kotlinx.coroutines.flow.Flow

/**
 * The native map (ADR-0008, `TechStack.md` §Maps): Google Maps Compose on Android, MapKit on iOS. It draws
 * [MapMarker]s, moves the camera on request and reports taps and the visible area; it owns no data and asks for no
 * permission (no my-location layer: [LocationProvider] does location).
 */
interface MapHost {
    /**
     * [initialCamera] is applied once, when the map first has a size; later changes are the user's gestures and
     * [cameraMoves]: each emission animates the camera there once ("center on me"), and one that arrives before the
     * map has a size is applied when it does. [onCameraMove] fires as the camera
     * starts to move, [onCameraIdle] fires whenever the camera comes to rest (including after
     * the first layout and after a move) with the visible area and the camera, so the caller can restore the same
     * view when the map is recreated (a tab switch). [onMapTap] fires on a tap that hits no marker (it closes the open
     * fart's sheet). [interactive] false turns every gesture off (the log sheet's location thumbnail); the camera
     * still follows [cameraMoves]. [leash] non-null is the log sheet's adjust mode (ADR-0032): the host draws the
     * circle faintly and keeps the camera target inside [MapLeash.bounds] (Google Maps target bounds, MapKit camera
     * boundary); null lifts both.
     */
    @Composable
    fun Content(
        markers: List<MapMarker>,
        initialCamera: MapCamera,
        cameraMoves: Flow<MapCamera>,
        onMarkerTap: (markerId: String) -> Unit,
        onMapTap: () -> Unit,
        onCameraMove: () -> Unit,
        onCameraIdle: (viewport: MapViewport, camera: MapCamera) -> Unit,
        interactive: Boolean,
        leash: MapLeash?,
        modifier: Modifier,
    )
}

/**
 * One thing drawn on the map. [lat]/[lng] are drawn as given, so the caller decides which point that is: the fuzzed
 * public point for anyone else's fart (ADR-0019), the precise point only for the owner's own (and the you-are-here
 * dot), a cell centre for a region bubble. Hosts never show coordinate text. [contentDescription] is the screen-reader
 * label (`screens/map.md` accessibility). [isPending]: the fart is still in the local write queue (`hasPendingWrites`);
 * hosts draw it at [PENDING_ALPHA]. [style] is what the host draws: the design-system visual of `MapMarkers.kt`, never
 * a stock pin. Every marker is centred on its point.
 */
data class MapMarker(
    val id: String,
    val lat: Double,
    val lng: Double,
    val contentDescription: String,
    val style: MarkerStyle,
    val isPending: Boolean = false,
) {
    companion object {
        const val PENDING_ALPHA = 0.5f
    }
}

/** The look of a [MapMarker]; display-ready text only, so a host never formats or translates anything. */
sealed interface MarkerStyle {
    /** `FartMarker`: the art of [avatarId] (the author's avatar) in the flavor ring of [flavorStep]; [mine] glows. */
    data class Fart(val avatarId: String?, val flavorStep: Int, val mine: Boolean) : MarkerStyle

    /** `OfficialMarker`: gold ring, ⭐ badge and the [tag] ("OFFICIAL", already in display caps); no flavor, no avatar. */
    data class Official(val glyph: String, val tag: String) : MarkerStyle

    /** `ClusterMarker`: a number bubble of [count] farts; tapping zooms in. [label] is the formatted count. */
    data class Cluster(val count: Int, val label: String) : MarkerStyle

    /** `RegionBubble`: a regional count of the last 7 days, sized by [size]; tapping zooms in. */
    data class Region(val label: String, val size: BubbleSize) : MarkerStyle

    /** `YouAreHere` without its tag: the user's own position. Not tappable. */
    data object Me : MarkerStyle
}
