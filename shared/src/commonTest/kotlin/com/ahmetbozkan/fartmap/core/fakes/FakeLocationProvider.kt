package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import kotlinx.coroutines.CompletableDeferred

/**
 * A scriptable [LocationProvider]. [status] is what `permission()` reports; [requestResult] is what a request returns
 * (and becomes the new status). Set [lookupGate] to hold `currentLocation()` until the test completes it.
 */
class FakeLocationProvider(
    var status: LocationPermission = LocationPermission.NOT_DETERMINED,
    var requestResult: LocationPermission = LocationPermission.GRANTED,
    var lookup: LocationLookup = LocationLookup.Found(DeviceLocation(41.05, 29.02)),
    var lastKnown: DeviceLocation? = null,
) : LocationProvider {
    var requests = 0
        private set
    var lookups = 0
        private set
    var settingsOpened = 0
        private set
    var lookupGate: CompletableDeferred<Unit>? = null

    /** Set to hold `requestPermission()` (the system prompt is showing) until the test completes it. */
    var requestGate: CompletableDeferred<Unit>? = null

    override suspend fun permission(): LocationPermission = status

    /** The `precise` flag of every request, in order. */
    val requestedPrecise = mutableListOf<Boolean>()

    /** What `upgradeToPrecise()` returns; when true, [lookup] becomes precise. */
    var upgradeResult: Boolean = false
    var upgrades = 0
        private set

    override suspend fun requestPermission(precise: Boolean): LocationPermission {
        requests++
        requestedPrecise += precise
        requestGate?.await()
        if (requestResult != LocationPermission.NOT_DETERMINED) status = requestResult
        return requestResult
    }

    override suspend fun upgradeToPrecise(): Boolean {
        upgrades++
        val found = lookup as? LocationLookup.Found
        if (upgradeResult && found != null) {
            lookup = LocationLookup.Found(DeviceLocation(found.location.lat, found.location.lng, isApproximate = false))
        }
        return upgradeResult
    }

    override suspend fun currentLocation(precise: Boolean): LocationLookup {
        lookups++
        lookupGate?.await()
        return lookup
    }

    override suspend fun lastKnownLocation(): DeviceLocation? = lastKnown

    override fun openAppSettings() {
        settingsOpened++
    }
}
