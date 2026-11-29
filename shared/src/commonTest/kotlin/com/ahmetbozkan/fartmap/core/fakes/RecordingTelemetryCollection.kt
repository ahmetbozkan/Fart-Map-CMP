package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.observability.TelemetryCollection

/** Records every switch the gate applies, as (enabled, discardUnsent) pairs. */
class RecordingTelemetryCollection : TelemetryCollection {
    val applied = mutableListOf<Pair<Boolean, Boolean>>()

    override fun apply(enabled: Boolean, discardUnsent: Boolean) {
        applied += enabled to discardUnsent
    }
}
