package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Distance

/**
 * A card's rough distance (`screens/nearby-carousel.md`): public points are fuzzed to about 1 km, so nothing finer
 * than "under 1 km"; whole kilometres above that.
 */
sealed interface DistanceBucket {
    data object UnderOneKm : DistanceBucket

    data class Km(val km: Int) : DistanceBucket

    companion object {
        private const val METERS_PER_KM = 1_000.0

        fun of(meters: Double): DistanceBucket =
            if (meters < METERS_PER_KM) UnderOneKm else Km(kotlin.math.round(meters / METERS_PER_KM).toInt())
    }
}

/** From the user's own fix to the fart's (fuzzed, for others' farts) point; null while the user's location is unknown. */
fun MapFart.distanceFrom(me: DeviceLocation?): DistanceBucket? =
    me?.let { DistanceBucket.of(Distance.meters(it.lat, it.lng, lat, lng)) }
