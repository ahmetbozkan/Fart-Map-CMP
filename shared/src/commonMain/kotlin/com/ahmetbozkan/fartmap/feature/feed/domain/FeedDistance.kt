package com.ahmetbozkan.fartmap.feature.feed.domain

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.Distance
import kotlin.math.roundToInt

/**
 * A feed row's "~800 m away" (feed decision 9): from the device to the fart's fuzzed public point, rounded so it never
 * claims more precision than the fuzzing has. Under 10 km: the nearest 100 m, at least 100 m. From 10 km: the nearest
 * kilometre. Only for a real device location, never the map camera.
 */
object FeedDistance {
    private const val FINE_STEP_M = 100
    private const val COARSE_STEP_M = 1_000
    private const val COARSE_FROM_M = 10_000

    fun roundedMeters(fromLat: Double, fromLng: Double, fart: MapFart): Int =
        round(Distance.meters(fromLat, fromLng, fart.lat, fart.lng))

    internal fun round(meters: Double): Int {
        val step = if (meters < COARSE_FROM_M) FINE_STEP_M else COARSE_STEP_M
        return maxOf(FINE_STEP_M, (meters / step).roundToInt() * step)
    }
}
