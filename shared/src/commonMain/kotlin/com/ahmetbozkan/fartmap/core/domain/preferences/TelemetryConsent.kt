package com.ahmetbozkan.fartmap.core.domain.preferences

/**
 * The user's answer to "share crash reports and usage stats?" (`telemetry_consent`, device-scoped, PRIV-03).
 * Opt-in for every age band (owner, issue #43): only [GRANTED] lets anything leave the device.
 * [UNAVAILABLE] means the store couldn't be read: collection stays off, but nothing is deleted and nobody is re-asked.
 */
enum class TelemetryConsent(val wireName: String?) {
    UNDECIDED(null),
    GRANTED("granted"),
    DENIED("denied"),
    UNAVAILABLE(null),
    ;

    companion object {
        /** A missing or unknown stored value reads as [UNDECIDED]. */
        fun fromWire(value: String?): TelemetryConsent = when (value) {
            GRANTED.wireName -> GRANTED
            DENIED.wireName -> DENIED
            else -> UNDECIDED
        }
    }
}
