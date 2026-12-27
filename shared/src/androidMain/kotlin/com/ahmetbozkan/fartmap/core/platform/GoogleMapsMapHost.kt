package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import com.ahmetbozkan.fartmap.core.design.components.ClusterMarker
import com.ahmetbozkan.fartmap.core.design.components.FartMarker
import com.ahmetbozkan.fartmap.core.design.components.MapMarkerGeometry
import com.ahmetbozkan.fartmap.core.design.components.OfficialMarker
import com.ahmetbozkan.fartmap.core.design.components.RegionBubble
import com.ahmetbozkan.fartmap.core.design.components.YouAreHere
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.Dash
import com.google.android.gms.maps.model.Gap
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.maps.android.compose.CameraPositionState
import com.google.maps.android.compose.Circle
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.GoogleMapComposable
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.MarkerComposable
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter

/** [MapHost] on Google Maps Compose. The API key comes from the manifest (`androidApp` flavor placeholder). */
internal class GoogleMapsMapHost(private val logger: Logger) : MapHost {

    @Composable
    override fun Content(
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
    ) {
        val currentOnMarkerTap by rememberUpdatedState(onMarkerTap)
        val currentOnMapTap by rememberUpdatedState(onMapTap)
        val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)
        val currentOnCameraMove by rememberUpdatedState(onCameraMove)
        val cameraPositionState = rememberCameraPositionState {
            position = CameraPosition.fromLatLngZoom(LatLng(initialCamera.lat, initialCamera.lng), initialCamera.zoom)
        }
        var mapLoaded by remember { mutableStateOf(false) }

        ReportCameraIdle(cameraPositionState, loaded = { mapLoaded }, onIdle = { v, c -> currentOnCameraIdle(v, c) })

        LaunchedEffect(cameraPositionState) {
            snapshotFlow { cameraPositionState.isMoving }.filter { it }.collect { currentOnCameraMove() }
        }

        // Moves wait for the loaded map (the projection exists then); the idle reporter above reports the result.
        LaunchedEffect(cameraPositionState, mapLoaded, cameraMoves) {
            if (!mapLoaded) return@LaunchedEffect
            cameraMoves.collect { camera -> animateTo(cameraPositionState, camera) }
        }

        val leashColor = MaterialTheme.colorScheme.primary
        val properties = remember(leash) {
            leash?.let { MAP_PROPERTIES.copy(latLngBoundsForCameraTarget = it.bounds.toLatLngBounds()) }
                ?: MAP_PROPERTIES
        }

        GoogleMap(
            modifier = modifier,
            cameraPositionState = cameraPositionState,
            properties = properties,
            uiSettings = if (interactive) UI_SETTINGS else STATIC_UI_SETTINGS,
            onMapLoaded = { mapLoaded = true },
            onMapClick = { if (interactive) currentOnMapTap() },
        ) {
            leash?.let { LeashCircle(it, leashColor) }
            markers.forEach { marker ->
                key(marker.id) {
                    val markerState = remember(marker.lat, marker.lng) { MarkerState(LatLng(marker.lat, marker.lng)) }
                    // The design-system visual rendered into the marker's bitmap; re-rendered when the marker changes.
                    MarkerComposable(
                        marker,
                        state = markerState,
                        contentDescription = marker.contentDescription,
                        anchor = CENTER,
                        zIndex = zIndexOf(marker.style),
                        onClick = {
                            currentOnMarkerTap(marker.id)
                            true // consumed: no info window (it would show text) and no camera jump
                        },
                    ) {
                        MarkerVisual(marker)
                    }
                }
            }
        }
    }

    /** The log sheet's 500 m circle: a faint dashed ring in the primary color (mockup frame 3). */
    @Composable
    @GoogleMapComposable
    private fun LeashCircle(leash: MapLeash, color: Color) {
        Circle(
            center = LatLng(leash.centerLat, leash.centerLng),
            radius = leash.radiusMeters,
            strokeColor = color.copy(alpha = LEASH_STROKE_ALPHA),
            strokeWidth = LEASH_STROKE_WIDTH,
            strokePattern = LEASH_DASHES,
            fillColor = color.copy(alpha = LEASH_FILL_ALPHA),
        )
    }

    private fun MapViewport.toLatLngBounds() = LatLngBounds(LatLng(south, west), LatLng(north, east))

    /** Reports the visible area once the map has loaded and every time the camera comes to rest. */
    @Composable
    private fun ReportCameraIdle(
        cameraPositionState: CameraPositionState,
        loaded: () -> Boolean,
        onIdle: (MapViewport, MapCamera) -> Unit,
    ) {
        val isLoaded by rememberUpdatedState(loaded)
        val currentOnIdle by rememberUpdatedState(onIdle)
        LaunchedEffect(cameraPositionState) {
            snapshotFlow { isLoaded() && !cameraPositionState.isMoving }
                .filter { it }
                .collect {
                    val bounds = cameraPositionState.projection?.visibleRegion?.latLngBounds ?: return@collect
                    val position = cameraPositionState.position
                    currentOnIdle(
                        MapViewport(
                            south = bounds.southwest.latitude,
                            west = bounds.southwest.longitude,
                            north = bounds.northeast.latitude,
                            east = bounds.northeast.longitude,
                        ),
                        MapCamera(
                            lat = position.target.latitude,
                            lng = position.target.longitude,
                            zoom = position.zoom.coerceIn(MapCamera.MIN_ZOOM, MapCamera.MAX_ZOOM),
                        ),
                    )
                }
        }
    }

    /** Padded by the glow's room, symmetric, so the visual's centre is the bitmap's centre ([CENTER] anchor). */
    @Composable
    private fun MarkerVisual(marker: MapMarker) {
        Box(Modifier.padding(MapMarkerGeometry.glowPad)) {
            when (val style = marker.style) {
                is MarkerStyle.Fart -> FartMarker(
                    content = avatarArt(style.avatarId),
                    flavorStep = style.flavorStep,
                    contentDescription = marker.contentDescription,
                    mine = style.mine,
                    pending = marker.isPending,
                )
                is MarkerStyle.Official -> OfficialMarker(
                    content = style.glyph,
                    tag = style.tag,
                    contentDescription = marker.contentDescription,
                )
                is MarkerStyle.Cluster -> ClusterMarker(count = style.count, label = style.label)
                is MarkerStyle.Region -> RegionBubble(
                    label = style.label,
                    size = style.size,
                    contentDescription = marker.contentDescription,
                )
                MarkerStyle.Me -> YouAreHere(showTag = false)
            }
        }
    }

    private fun zIndexOf(style: MarkerStyle): Float = when (style) {
        MarkerStyle.Me -> Z_ME
        is MarkerStyle.Official -> Z_OFFICIAL
        else -> 0f
    }

    private suspend fun animateTo(state: CameraPositionState, camera: MapCamera) {
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.fromLatLngZoom(LatLng(camera.lat, camera.lng), camera.zoom),
        )
        try {
            state.animate(update)
        } catch (interrupted: CancellationException) {
            // A gesture stops the animation with a CancellationException; only a cancelled collector rethrows.
            currentCoroutineContext().ensureActive()
            logger.debug(
                feature = "map",
                operation = "camera_move",
                event = "camera_move_interrupted",
                attributes = mapOf("reason" to interrupted::class.simpleName.orEmpty()),
            )
        }
    }

    private companion object {
        val CENTER = Offset(0.5f, 0.5f)
        const val LEASH_STROKE_ALPHA = 0.55f
        const val LEASH_FILL_ALPHA = 0.06f
        const val LEASH_STROKE_WIDTH = 4f
        val LEASH_DASHES = listOf(Dash(24f), Gap(16f))
        const val Z_OFFICIAL = 1f
        const val Z_ME = 2f

        /** The dark neon style (`screens/map.md`), built from the design tokens; no POI or transit clutter. */
        val MAP_PROPERTIES = MapProperties(mapStyleOptions = MapStyleOptions(darkNeonStyle()))

        // Zoom buttons, toolbar and my-location button off: gestures cover zoom, and the shared "center on me"
        // button (STORY-01-03-04) and the FAB (EPIC-01-04) take that space.
        val UI_SETTINGS = MapUiSettings(
            zoomControlsEnabled = false,
            mapToolbarEnabled = false,
            myLocationButtonEnabled = false,
        )

        /** The Log Fart thumbnail: no gestures at all, so it reads as a picture inside a scrolling form. */
        val STATIC_UI_SETTINGS = UI_SETTINGS.copy(
            scrollGesturesEnabled = false,
            zoomGesturesEnabled = false,
            rotationGesturesEnabled = false,
            tiltGesturesEnabled = false,
            scrollGesturesEnabledDuringRotateOrZoom = false,
        )
    }
}
