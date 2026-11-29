package com.ahmetbozkan.fartmap.core.observability

/**
 * Switches crash and analytics collection on this install (implemented in `firebaseData`). [enabled] is honored only
 * by `prod` builds; `dev` always stays off (ADR-0015). [discardUnsent] deletes crash reports cached on the device.
 */
fun interface TelemetryCollection {
    fun apply(enabled: Boolean, discardUnsent: Boolean)
}
