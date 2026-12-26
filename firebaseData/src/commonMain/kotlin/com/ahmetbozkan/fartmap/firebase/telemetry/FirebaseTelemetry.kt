package com.ahmetbozkan.fartmap.firebase.telemetry

import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.Severity
import com.ahmetbozkan.fartmap.core.observability.TelemetryCollection
import com.ahmetbozkan.fartmap.core.observability.format
import com.ahmetbozkan.fartmap.core.observability.toAppError
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.analytics.FirebaseAnalytics
import dev.gitlive.firebase.analytics.analytics
import dev.gitlive.firebase.crashlytics.FirebaseCrashlytics
import dev.gitlive.firebase.crashlytics.crashlytics
import kotlin.concurrent.Volatile

/**
 * Startup switch: the first call in each shell (`FartMapApplication.onCreate`, umbrella `startApp`), before Koin.
 * Turns both collections off on every launch, which also overrides the persisted "on" that `prod` builds before
 * STORY-01-06-06 wrote. Collection comes back on only through [FirebaseTelemetryCollection] after consent.
 */
object FirebaseTelemetry {
    fun configure() {
        Firebase.crashlytics.setCrashlyticsCollectionEnabled(false)
        Firebase.analytics.setAnalyticsCollectionEnabled(false)
    }
}

/** Whether crash collection is on right now. Off until the stored consent says otherwise. */
internal class CollectionSwitch {
    @Volatile
    var isOn: Boolean = false
}

/**
 * Drops every record while collection is off. Crashlytics would keep them on the device and send them after a later
 * "yes", so nothing from before the answer may reach it (PRIV-03).
 */
internal class ConsentedLogSink(private val switch: CollectionSwitch, private val sink: LogSink) : LogSink {
    override fun emit(record: LogRecord) {
        if (switch.isOn) sink.emit(record)
    }
}

/**
 * Applies the consent decided by `TelemetryConsentGate` (PRIV-03): collection is on only for a `prod` build with
 * consent. `dev` builds stay off whatever the answer (ADR-0015), so test sessions never reach production dashboards.
 */
internal class FirebaseTelemetryCollection(
    private val environment: AppEnvironment,
    private val crashlytics: FirebaseCrashlytics,
    private val analytics: FirebaseAnalytics,
    private val switch: CollectionSwitch,
    private val logger: Logger,
) : TelemetryCollection {
    override fun apply(enabled: Boolean, discardUnsent: Boolean) {
        val on = enabled && environment == AppEnvironment.PROD
        switch.isOn = false
        try {
            crashlytics.setCrashlyticsCollectionEnabled(on)
            analytics.setAnalyticsCollectionEnabled(on)
            if (!on && discardUnsent) crashlytics.deleteUnsentReports()
            switch.isOn = on
        } catch (
            @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; logged, collection is retried next start
            failure: Exception,
        ) {
            // A throw here would end the gate's collector and crash the app. The startup switch already left
            // collection off, so failing here fails closed. No consent value in the log.
            logger.warn(
                feature = "telemetry",
                operation = "apply_consent",
                event = "telemetry_apply_failed",
                error = failure.toAppError(),
            )
        }
    }
}

/**
 * Forwards INFO+ records to Crashlytics as breadcrumbs and ERROR records as non-fatals. Custom keys are limited to
 * feature, operation and error category (Observability.md §3). Records arrive already redacted from the Logger.
 */
internal class CrashlyticsLogSink(private val crashlytics: FirebaseCrashlytics) : LogSink {
    override fun emit(record: LogRecord) {
        if (record.severity < Severity.INFO) return
        crashlytics.log(record.format())
        if (record.severity == Severity.ERROR) {
            crashlytics.recordException(
                record.throwable ?: LoggedError(record.eventName),
                mapOf(
                    "feature" to record.feature,
                    "operation" to record.operation,
                    "error_category" to (record.errorCategory ?: "none"),
                ),
            )
        }
    }
}

/** Stand-in throwable for an ERROR record that had no exception, so Crashlytics still groups it by event name. */
internal class LoggedError(eventName: String) : Exception(eventName)

/** Sends events to Firebase Analytics and mirrors them as DEBUG logs (visible in the dev console, not in prod). */
internal class FirebaseAnalyticsTracker(
    private val analytics: FirebaseAnalytics,
    private val logger: Logger,
) : AnalyticsTracker {
    override fun track(event: AnalyticsEvent) {
        analytics.logEvent(event.name, event.params)
        logger.debug("analytics", "track", event.name, event.params.mapValues { it.value.toString() })
    }
}
