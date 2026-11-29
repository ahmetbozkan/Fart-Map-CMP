package com.ahmetbozkan.fartmap.core.data.consent

import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.TelemetryCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * Applies the stored telemetry consent to crash and analytics collection (PRIV-03, owner issue #43): on only for
 * GRANTED. UNDECIDED and DENIED also discard crash reports cached on the device, so nothing collected without a "yes"
 * is ever sent (this drops reports cached by older builds too, on purpose). UNAVAILABLE (a broken store) keeps
 * collection off but deletes nothing, because the answer is unknown.
 *
 * Started eagerly at app start; the shells have already turned collection off before Koin starts.
 */
class TelemetryConsentGate(
    private val preferences: PreferencesRepository,
    private val collection: TelemetryCollection,
    private val logger: Logger,
) {
    fun start(scope: CoroutineScope): Job = preferences.telemetryConsent
        .distinctUntilChanged()
        .onEach(::applyConsent)
        .launchIn(scope)

    private fun applyConsent(consent: TelemetryConsent) {
        when (consent) {
            TelemetryConsent.GRANTED -> collection.apply(enabled = true, discardUnsent = false)
            TelemetryConsent.UNDECIDED,
            TelemetryConsent.DENIED,
            -> collection.apply(enabled = false, discardUnsent = true)
            TelemetryConsent.UNAVAILABLE -> collection.apply(enabled = false, discardUnsent = false)
        }
        // DEBUG only, on purpose: the Crashlytics sink drops records below INFO and the console shows DEBUG in `dev`
        // only, so the choice never leaves the device. Never raise this severity (pinned by TelemetryConsentGateTest).
        logger.debug(
            feature = "telemetry",
            operation = "apply_consent",
            event = "telemetry_consent_applied",
            attributes = mapOf("consent" to consent.name),
        )
    }
}
