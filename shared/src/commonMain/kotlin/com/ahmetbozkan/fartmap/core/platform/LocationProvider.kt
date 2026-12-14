package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission

/**
 * Foreground device location (ADR-0008): Play Services Location on Android, Core Location on iOS. Asked in context
 * only, on the first "center on me" tap (owner, issue #25); never background. Implementations never throw: failures
 * are typed results plus a structured log that carries no coordinates.
 */
interface LocationProvider {
    /** The current permission, without prompting. */
    suspend fun permission(): LocationPermission

    /**
     * Shows the OS prompt when the OS still allows it and returns the decision. NOT_DETERMINED means the request
     * ended without a decision (the Android Activity was recreated under the prompt). [precise] is the log sheet's ask
     * (ADR-0032): Android asks fine location as well (the user may still pick "Approximate"); map centring keeps the
     * coarse ask. iOS asks when-in-use either way (the user owns the Precise toggle).
     */
    suspend fun requestPermission(precise: Boolean = false): LocationPermission

    /**
     * A fresh foreground fix: about hundred-metre accuracy, or the best the permission allows when [precise] (logging
     * a fart). A fix under reduced accuracy is marked approximate.
     */
    suspend fun currentLocation(precise: Boolean = false): LocationLookup

    /**
     * "Turn on precise" on an approximate fix (ADR-0032 decision 4). Android shows the OS prompt for precise location
     * while it still may, else opens this app's settings; iOS opens the settings (the Precise toggle lives there).
     * Returns whether precise location is held afterwards.
     */
    suspend fun upgradeToPrecise(): Boolean

    /** The platform's cached fix, if any and if permitted; null otherwise. Doesn't wait for a new fix. */
    suspend fun lastKnownLocation(): DeviceLocation?

    /** Opens this app's page in the system settings (where a blocked permission can be granted). */
    fun openAppSettings()
}
