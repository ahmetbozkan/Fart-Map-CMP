package com.ahmetbozkan.fartmap.core.domain.location

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sqrt

/**
 * How far a logged fart may wander from the device fix (ADR-0032 decision 3): a circle of [radiusMeters] around
 * [centerLat]/[centerLng]. The log sheet's adjust mode puts it on the Map tab's map: the host draws the circle and
 * keeps the camera target inside [bounds]; [clamp] then pulls the chosen centre onto the circle when the bounding box
 * corner let it slip past. A client check only: the server can't know the true fix.
 */
data class MapLeash(
    val centerLat: Double,
    val centerLng: Double,
    val radiusMeters: Double = DEFAULT_RADIUS_METERS,
) {
    private val metersPerDegreeLng: Double
        get() = METERS_PER_DEGREE_LAT * max(cos(centerLat * PI / DEGREES_HALF_TURN), MIN_COS)

    /** The circle's bounding box: what Google Maps and MapKit can clamp the camera target to. */
    val bounds: MapViewport
        get() {
            val dLat = radiusMeters / METERS_PER_DEGREE_LAT
            val dLng = radiusMeters / metersPerDegreeLng
            return MapViewport(
                south = (centerLat - dLat).coerceAtLeast(-MAX_LAT),
                west = centerLng - dLng,
                north = (centerLat + dLat).coerceAtMost(MAX_LAT),
                east = centerLng + dLng,
            )
        }

    /** [lat]/[lng] when inside the circle, else the point on its edge in the same direction (local flat projection). */
    fun clamp(lat: Double, lng: Double): DeviceLocation {
        val north = (lat - centerLat) * METERS_PER_DEGREE_LAT
        val east = (lng - centerLng) * metersPerDegreeLng
        val distance = sqrt(north * north + east * east)
        if (distance <= radiusMeters) return DeviceLocation(lat, lng)
        val scale = radiusMeters / distance
        return DeviceLocation(
            lat = centerLat + north * scale / METERS_PER_DEGREE_LAT,
            lng = centerLng + east * scale / metersPerDegreeLng,
        )
    }

    companion object {
        const val DEFAULT_RADIUS_METERS = 500.0
        private const val METERS_PER_DEGREE_LAT = 111_320.0
        private const val DEGREES_HALF_TURN = 180.0
        private const val MAX_LAT = 85.0

        /** Keeps the longitude span finite near the poles. */
        private const val MIN_COS = 0.01
    }
}
