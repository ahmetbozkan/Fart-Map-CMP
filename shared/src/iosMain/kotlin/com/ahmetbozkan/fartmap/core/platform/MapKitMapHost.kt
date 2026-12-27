@file:OptIn(ExperimentalForeignApi::class, ExperimentalComposeUiApi::class)

package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.viewinterop.UIKitInteropInteractionMode
import androidx.compose.ui.viewinterop.UIKitInteropProperties
import androidx.compose.ui.viewinterop.UIKitView
import com.ahmetbozkan.fartmap.core.design.FartMapColors
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.useContents
import kotlinx.coroutines.flow.Flow
import platform.CoreGraphics.CGRectMake
import platform.CoreLocation.CLLocationCoordinate2DMake
import platform.Foundation.NSNumber
import platform.Foundation.NSSelectorFromString
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKCircle
import platform.MapKit.MKCircleRenderer
import platform.MapKit.MKCoordinateRegionMake
import platform.MapKit.MKCoordinateSpanMake
import platform.MapKit.MKMapCameraBoundary
import platform.MapKit.MKMapTypeMutedStandard
import platform.MapKit.MKMapView
import platform.MapKit.MKMapViewDelegateProtocol
import platform.MapKit.MKOverlayProtocol
import platform.MapKit.MKOverlayRenderer
import platform.MapKit.MKPointAnnotation
import platform.MapKit.MKPointOfInterestFilter
import platform.MapKit.addOverlay
import platform.MapKit.removeOverlay
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizer
import platform.UIKit.UIGestureRecognizerDelegateProtocol
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UITapGestureRecognizer
import platform.UIKit.UITouch
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.darwin.NSObject

/**
 * [MapHost] on MapKit: an `MKMapView` inside Compose. Kotlin over `platform.MapKit`, so no Swift bridge is needed.
 * The map is dark and muted with no POIs (the dark neon style, `screens/map.md`); each marker is the design-system
 * visual drawn natively in UIKit from the same tokens and geometry ([MapKitMarkerViews]), never a stock pin.
 * Annotations carry no title, so nothing but the visual is drawn; the label goes to VoiceOver only.
 */
internal class MapKitMapHost(private val logger: Logger) : MapHost {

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
        val currentOnCameraIdle by rememberUpdatedState(onCameraIdle)
        val currentOnCameraMove by rememberUpdatedState(onCameraMove)
        val currentOnMapTap by rememberUpdatedState(onMapTap)
        // Gesture recognizers hold their target and delegate weakly, so the composition keeps the handler alive.
        val tapHandler = remember { MapTapHandler { currentOnMapTap() } }
        // MKMapView holds its delegate weakly, so the composition keeps it alive.
        val pictures = remember { AvatarPictures(logger) }
        val delegate = remember {
            MapDelegate(
                pictures = pictures,
                onTap = { currentOnMarkerTap(it) },
                onCameraMove = { currentOnCameraMove() },
                onCameraIdle = { viewport, camera -> currentOnCameraIdle(viewport, camera) },
                logger = logger,
            )
        }
        val mapView = remember {
            FartMapView(initialCamera).apply {
                this.delegate = delegate
                applyDarkNeonStyle()
                installTapHandler(tapHandler)
            }
        }
        val annotations = remember { mutableMapOf<String, FartAnnotation>() }

        LaunchedEffect(markers) {
            pictures.load(markers.mapNotNull { (it.style as? MarkerStyle.Fart)?.avatarId })
            mapView.sync(annotations, markers)
        }
        LaunchedEffect(cameraMoves) { cameraMoves.collect { mapView.moveTo(it) } }
        // Applied at composition, before any camera move queued with the same change runs: a boundary left over from
        // adjust mode would clamp the move back to where the map was.
        SideEffect { mapView.applyLeash(leash) }

        UIKitView(
            factory = { mapView },
            modifier = modifier,
            // Applied before the view is first shown (unlike an effect), so a thumbnail is never briefly draggable.
            update = { view ->
                view.scrollEnabled = interactive
                view.zoomEnabled = interactive
                view.rotateEnabled = interactive
                view.pitchEnabled = interactive
            },
            properties = UIKitInteropProperties(
                interactionMode = UIKitInteropInteractionMode.NonCooperative,
                isNativeAccessibilityEnabled = true,
            ),
        )
    }
}

/**
 * Applies the initial camera on the first layout with a real size: MapKit has no zoom level, so the span depends on
 * the view's bounds, which Compose only sets after its own layout pass. Until then [cameraApplied] is false and the
 * delegate ignores MapKit's default (whole-world) region. A [moveTo] before that replaces the camera to apply.
 */
private class FartMapView(private var pendingCamera: MapCamera) : MKMapView(frame = CGRectMake(0.0, 0.0, 0.0, 0.0)) {
    var cameraApplied = false
        private set

    override fun layoutSubviews() {
        super.layoutSubviews()
        if (cameraApplied) return
        val width = laidOutWidth() ?: return
        cameraApplied = true
        applyCamera(pendingCamera, width, animated = false)
    }

    private var leashOverlay: MKCircle? = null

    /**
     * The log sheet's adjust mode: the 500 m circle as an overlay, and the camera's centre kept inside its bounding
     * box (`cameraBoundary`, iOS 13+). Null removes both.
     */
    private var appliedLeash: MapLeash? = null

    fun applyLeash(leash: MapLeash?) {
        if (leash == appliedLeash) return
        appliedLeash = leash
        leashOverlay?.let { removeOverlay(it) }
        leashOverlay = null
        if (leash == null) {
            setCameraBoundary(null, animated = false)
            return
        }
        val center = CLLocationCoordinate2DMake(leash.centerLat, leash.centerLng)
        val circle = MKCircle.circleWithCenterCoordinate(center, radius = leash.radiusMeters)
        leashOverlay = circle
        addOverlay(circle)
        val bounds = leash.bounds
        val span = MKCoordinateSpanMake(bounds.north - bounds.south, bounds.east - bounds.west)
        val region = MKCoordinateRegionMake(center, span)
        setCameraBoundary(MKMapCameraBoundary(coordinateRegion = region), animated = true)
    }

    /** "Center on me": animates there once laid out, or makes it the first camera if not yet. */
    fun moveTo(camera: MapCamera) {
        val width = laidOutWidth()
        if (!cameraApplied || width == null) {
            pendingCamera = camera
        } else {
            applyCamera(camera, width, animated = true)
        }
    }

    private fun laidOutWidth(): Double? {
        val (width, height) = bounds.useContents { size.width to size.height }
        return width.takeIf { width > 0 && height > 0 }
    }

    // Width-driven region: a near-zero latitude span lets the view's aspect decide the height, so the longitude span
    // (and so the zoom) is exactly the camera's. The center stays inside MapKit's Mercator range, and regionThatFits
    // makes the region valid before setRegion sees it (an invalid one raises an NSException).
    private fun applyCamera(camera: MapCamera, width: Double, animated: Boolean) {
        val region = MKCoordinateRegionMake(
            CLLocationCoordinate2DMake(camera.lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT), camera.lng),
            MKCoordinateSpanMake(MIN_LAT_DELTA, camera.lngSpan(widthPoints = width)),
        )
        setRegion(regionThatFits(region), animated = animated)
    }
}

/** Dark, muted, no points of interest: the iOS take on the dark neon map. */
private fun MKMapView.applyDarkNeonStyle() {
    overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
    mapType = MKMapTypeMutedStandard
    pointOfInterestFilter = MKPointOfInterestFilter.filterExcludingAllCategories
    showsCompass = false
}

private const val MAX_MERCATOR_LAT = 85.0
private const val LEASH_STROKE_ALPHA = 0.55f
private const val LEASH_FILL_ALPHA = 0.06f
private const val LEASH_LINE_WIDTH = 2.0
private const val LEASH_DASH = 8.0
private const val LEASH_GAP = 6.0

private fun Color.toUiColor(alpha: Float): UIColor = UIColor.colorWithRed(
    red = red.toDouble(),
    green = green.toDouble(),
    blue = blue.toDouble(),
    alpha = alpha.toDouble(),
)
private const val MIN_LAT_DELTA = 1e-6

/** Diffs the annotations against [markers] by id: removes gone ones, adds new ones, replaces changed ones. */
private fun MKMapView.sync(current: MutableMap<String, FartAnnotation>, markers: List<MapMarker>) {
    val wanted = markers.associateBy { it.id }
    (current.keys - wanted.keys).forEach { id -> current.remove(id)?.let { removeAnnotation(it) } }
    for (marker in markers) {
        val existing = current[marker.id]
        if (existing?.marker == marker) continue
        existing?.let { removeAnnotation(it) }
        val annotation = FartAnnotation(marker)
        current[marker.id] = annotation
        addAnnotation(annotation)
    }
}

private class FartAnnotation(val marker: MapMarker) : MKPointAnnotation() {
    init {
        setCoordinate(CLLocationCoordinate2DMake(marker.lat, marker.lng))
    }
}

private class MapDelegate(
    private val pictures: AvatarPictures,
    private val onTap: (String) -> Unit,
    private val onCameraMove: () -> Unit,
    private val onCameraIdle: (MapViewport, MapCamera) -> Unit,
    private val logger: Logger,
) : NSObject(), MKMapViewDelegateProtocol {

    // @ObjCSignatureOverride: several MKMapViewDelegate methods share these Kotlin signatures (didSelect/didDeselect,
    // regionWill/regionDid), which Kotlin would otherwise reject as conflicting overloads.

    // A fresh view per annotation (no reuse): markers are few (clustered), and each style has its own layout.
    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, viewForAnnotation: MKAnnotationProtocol): MKAnnotationView? {
        val annotation = viewForAnnotation as? FartAnnotation ?: return null
        return MapKitMarkerViews.annotationView(annotation, annotation.marker, pictures)
    }

    /** The leash circle (the only overlay): a faint dashed ring in the primary color, as on Android. */
    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, rendererForOverlay: MKOverlayProtocol): MKOverlayRenderer {
        val circle = rendererForOverlay as? MKCircle ?: return MKOverlayRenderer(overlay = rendererForOverlay)
        return MKCircleRenderer(circle = circle).apply {
            val primary = FartMapColors.primary
            strokeColor = primary.toUiColor(LEASH_STROKE_ALPHA)
            fillColor = primary.toUiColor(LEASH_FILL_ALPHA)
            lineWidth = LEASH_LINE_WIDTH
            lineDashPattern = listOf(NSNumber(double = LEASH_DASH), NSNumber(double = LEASH_GAP))
        }
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, didSelectAnnotationView: MKAnnotationView) {
        val annotation = didSelectAnnotationView.annotation as? FartAnnotation ?: return
        // Deselect at once, so tapping the same marker again selects (and reports) it again.
        mapView.deselectAnnotation(annotation, animated = false)
        onTap(annotation.marker.id)
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionWillChangeAnimated: Boolean) {
        if ((mapView as? FartMapView)?.cameraApplied == true) onCameraMove()
    }

    @ObjCSignatureOverride
    override fun mapView(mapView: MKMapView, regionDidChangeAnimated: Boolean) {
        if ((mapView as? FartMapView)?.cameraApplied != true) return
        val width = mapView.bounds.useContents { size.width }
        val (viewport, camera) = mapView.region.useContents {
            MapViewport.fromCenterSpan(center.latitude, center.longitude, span.latitudeDelta, span.longitudeDelta) to
                MapCamera.fromRegion(center.latitude, center.longitude, span.longitudeDelta, width)
        }
        if (viewport == null || camera == null) {
            logger.warn(feature = "map", operation = "camera_idle", event = "region_invalid")
        } else {
            onCameraIdle(viewport, camera)
        }
    }
}

/**
 * Reports a single tap on the map itself (not on a marker) as [onTap]. A touch on a marker is refused at touch-down
 * (by the time the tap is recognized the tapped marker may already be redrawn). It waits for a double tap to fail, so
 * MapKit's double-tap zoom never closes the sheet, and recognizes alongside MapKit's gestures, so panning still works.
 */
private class MapTapHandler(private val onTap: () -> Unit) : NSObject(), UIGestureRecognizerDelegateProtocol {

    @OptIn(BetaInteropApi::class)
    @ObjCAction
    fun handleTap(recognizer: UITapGestureRecognizer) {
        if (recognizer.state == UIGestureRecognizerStateEnded) onTap()
    }

    override fun gestureRecognizer(gestureRecognizer: UIGestureRecognizer, shouldReceiveTouch: UITouch): Boolean =
        !shouldReceiveTouch.view.isInsideAnnotation()

    @ObjCSignatureOverride
    override fun gestureRecognizer(
        gestureRecognizer: UIGestureRecognizer,
        shouldRecognizeSimultaneouslyWithGestureRecognizer: UIGestureRecognizer,
    ): Boolean = true
}

private fun MKMapView.installTapHandler(handler: MapTapHandler) {
    val doubleTap = UITapGestureRecognizer().apply {
        numberOfTapsRequired = 2u
        cancelsTouchesInView = false
        delaysTouchesEnded = false
        delegate = handler
    }
    val tap = UITapGestureRecognizer(target = handler, action = NSSelectorFromString("handleTap:")).apply {
        cancelsTouchesInView = false
        delaysTouchesEnded = false
        delegate = handler
        requireGestureRecognizerToFail(doubleTap)
    }
    addGestureRecognizer(doubleTap)
    addGestureRecognizer(tap)
}

private fun UIView?.isInsideAnnotation(): Boolean {
    var view = this
    while (view != null) {
        if (view is MKAnnotationView) return true
        view = view.superview
    }
    return false
}
