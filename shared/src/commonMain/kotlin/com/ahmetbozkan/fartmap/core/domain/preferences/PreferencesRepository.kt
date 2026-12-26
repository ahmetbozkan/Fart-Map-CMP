package com.ahmetbozkan.fartmap.core.domain.preferences

import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Local preferences (DataStore, LocalData.md §5). Keys are added by the feature that first needs them.
 * Device-scoped keys survive sign-out; user-scoped keys are wiped by [clearUserScoped].
 * Never throws: reads fall back to safe defaults on a storage error, writes return a typed failure.
 */
@Suppress("TooManyFunctions") // a getter and a setter per preference
interface PreferencesRepository {
    /** True exactly once per install: the first call returns true, every later call false. Device-scoped. */
    suspend fun consumeFirstOpen(): Boolean

    /** The visibility the user last picked, or null if never set. An unknown stored value reads as PRIVATE. */
    suspend fun lastVisibilityMode(): VisibilityMode?

    suspend fun setLastVisibilityMode(mode: VisibilityMode): AppResult<Unit>

    /**
     * When this user's last log was handed off on this device (`last_log_at_ms`, user-scoped), or null. Drives the log
     * sheet's 60 s cooldown (ADR-0033); the server's rule stays authoritative. A storage error reads as null.
     */
    suspend fun lastLogAtEpochMs(): Long?

    suspend fun setLastLogAtEpochMs(epochMs: Long): AppResult<Unit>

    /** The map filter last picked (`map_filter_last_selected`, device-scoped); EVERYONE if never set or unknown. */
    suspend fun mapFilter(): MapFilter

    suspend fun setMapFilter(filter: MapFilter): AppResult<Unit>

    /**
     * The Feed segment last used (`feed_segment_last_selected`, user-scoped: who you follow is per account). Null when
     * never set, unknown or unreadable, so the Feed picks its first-open default (feed decision 2).
     */
    suspend fun feedSegment(): FeedSegment?

    suspend fun setFeedSegment(segment: FeedSegment): AppResult<Unit>

    /**
     * True exactly once per signed-in user: the first call records that the account-link nudge was shown and returns
     * true, every later call returns false (`account_link_nudge_shown_at`, user-scoped, cleared by [clearUserScoped]).
     * A storage error reads as false: never nag when the store is broken.
     */
    suspend fun consumeAccountLinkNudge(): Boolean

    /**
     * True exactly once per signed-in user (`first_log_line_shown`, user-scoped): the confirmation card's first-log line.
     * A storage error reads as false (a pool line instead).
     */
    suspend fun consumeFirstLogLine(): Boolean

    /**
     * True while the starter pack may still be offered (`20-store/screens/starter-pack.md` decisions 6 and 7): the
     * first-log line has shown and the offer hasn't. A storage error reads as false.
     */
    suspend fun isStarterPackOfferDue(): Boolean

    /**
     * Spends the one starter pack offer (`starter_pack_offer_shown`, user-scoped): true only when it was due. A storage
     * error reads as false: never offer twice.
     */
    suspend fun consumeStarterPackOffer(): Boolean

    /** True on the first call of the install: this is the first time on the map (`map_visited`, device-scoped). */
    suspend fun consumeFirstMapVisit(): Boolean

    /** True until the hint at 💨 has shown or was overtaken (`map_hint_shown`, device-scoped). An error reads as false. */
    suspend fun isMapHintDue(): Boolean

    suspend fun setMapHintShown(): AppResult<Unit>

    /**
     * "Play sounds on tap" (`play_marker_sounds_enabled`, device-scoped, survives sign-out): whether a marker tap plays
     * the fart's sound. True when never set; a storage error is logged and reads as true (the documented default).
     */
    val playMarkerSounds: Flow<Boolean>

    /** A failed write is logged by the repository; callers keep the choice for the session. */
    suspend fun setPlayMarkerSounds(enabled: Boolean): AppResult<Unit>

    /**
     * Crash-report and usage-stats consent (`telemetry_consent`, device-scoped, survives sign-out). UNDECIDED when never
     * set or unknown; a storage error is logged and reads as UNAVAILABLE.
     */
    val telemetryConsent: Flow<TelemetryConsent>

    suspend fun setTelemetryConsent(granted: Boolean): AppResult<Unit>

    /** Removes everything tied to the signed-in user (sign-out, account switch). */
    suspend fun clearUserScoped(): AppResult<Unit>

    /** True once an under-13 birth year was declared on this install (device-scoped, survives sign-out). */
    val ageGateBlocked: Flow<Boolean>

    /**
     * True the first time on this install, when a year under 13 may still be corrected; false ever after. Survives
     * sign-out. Stores no year.
     */
    suspend fun consumeAgeQuestion(): Boolean

    suspend fun blockAgeGate(): AppResult<Unit>
}
