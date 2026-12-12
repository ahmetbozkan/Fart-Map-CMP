package com.ahmetbozkan.fartmap.core.domain.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Great-circle distance (haversine), good to well under a percent at map scales. */
object Distance {
    private const val EARTH_RADIUS_M = 6_371_000.0
    private const val DEG_TO_RAD = kotlin.math.PI / 180.0

    fun meters(fromLat: Double, fromLng: Double, toLat: Double, toLng: Double): Double {
        val dLat = (toLat - fromLat) * DEG_TO_RAD
        val dLng = (toLng - fromLng) * DEG_TO_RAD
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(fromLat * DEG_TO_RAD) * cos(toLat * DEG_TO_RAD) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_M * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
