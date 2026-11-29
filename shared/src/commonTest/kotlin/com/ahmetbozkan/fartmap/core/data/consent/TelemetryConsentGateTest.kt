package com.ahmetbozkan.fartmap.core.data.consent

import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.RecordingTelemetryCollection
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.Severity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** STORY-01-06-06 acceptance 2: collection follows the stored consent; only GRANTED turns it on. */
@OptIn(ExperimentalCoroutinesApi::class)
class TelemetryConsentGateTest {
    private val prefs = FakePreferencesRepository()
    private val collection = RecordingTelemetryCollection()
    private val logs = mutableListOf<LogRecord>()
    private val gate = TelemetryConsentGate(prefs, collection, Logger(listOf(LogSink { logs += it })))

    @Test
    fun onlyGrantedEnablesAndRefusalsDiscardUnsentReports() = runTest(UnconfinedTestDispatcher()) {
        gate.start(backgroundScope)
        assertEquals(listOf(false to true), collection.applied, "UNDECIDED: off, discard")

        prefs.consent.value = TelemetryConsent.GRANTED
        prefs.consent.value = TelemetryConsent.DENIED

        assertEquals(listOf(false to true, true to false, false to true), collection.applied)
        assertEquals(listOf("UNDECIDED", "GRANTED", "DENIED"), logs.map { it.attributes["consent"] })
        assertEquals(setOf(Severity.DEBUG), logs.map { it.severity }.toSet(), "the choice must stay below INFO")
    }

    @Test
    fun anUnreadableStoreKeepsCollectionOffWithoutDiscarding() = runTest(UnconfinedTestDispatcher()) {
        prefs.consent.value = TelemetryConsent.UNAVAILABLE

        gate.start(backgroundScope)

        assertEquals(listOf(false to false), collection.applied)
    }

    @Test
    fun anUnchangedValueIsNotReapplied() = runTest(UnconfinedTestDispatcher()) {
        prefs.consent.value = TelemetryConsent.GRANTED
        gate.start(backgroundScope)

        prefs.consent.value = TelemetryConsent.GRANTED
        prefs.consent.value = TelemetryConsent.DENIED
        prefs.consent.value = TelemetryConsent.DENIED

        assertEquals(listOf(true to false, false to true), collection.applied)
    }
}
