package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

class FakePreferencesRepository : PreferencesRepository {
    var firstOpenDone = false
    var lastVisibility: VisibilityMode? = null
    var userScopedClears = 0
    var clearError: AppError? = null

    /** Set to hold `setLastVisibilityMode` until the test completes it. */
    var visibilitySaveGate: CompletableDeferred<Unit>? = null

    override suspend fun consumeFirstOpen(): Boolean = (!firstOpenDone).also { firstOpenDone = true }

    override suspend fun lastVisibilityMode(): VisibilityMode? = lastVisibility

    /** The cooldown clock (`last_log_at_ms`). */
    var lastLogAt: Long? = null

    override suspend fun lastLogAtEpochMs(): Long? = lastLogAt

    override suspend fun setLastLogAtEpochMs(epochMs: Long): AppResult<Unit> {
        lastLogAt = epochMs
        return AppResult.Success(Unit)
    }

    override suspend fun setLastVisibilityMode(mode: VisibilityMode): AppResult<Unit> {
        visibilitySaveGate?.await()
        lastVisibility = mode
        return AppResult.Success(Unit)
    }

    var savedMapFilter: MapFilter = MapFilter.DEFAULT
    var mapFilterWrites = 0

    override suspend fun mapFilter(): MapFilter = savedMapFilter

    override suspend fun setMapFilter(filter: MapFilter): AppResult<Unit> {
        savedMapFilter = filter
        mapFilterWrites++
        return AppResult.Success(Unit)
    }

    var savedFeedSegment: FeedSegment? = null
    var feedSegmentWrites = 0

    override suspend fun feedSegment(): FeedSegment? = savedFeedSegment

    override suspend fun setFeedSegment(segment: FeedSegment): AppResult<Unit> {
        savedFeedSegment = segment
        feedSegmentWrites++
        return AppResult.Success(Unit)
    }

    var nudgeConsumed = false

    /** Set to hold `consumeAccountLinkNudge` until the test completes it. */
    var nudgeGate: CompletableDeferred<Unit>? = null

    override suspend fun consumeAccountLinkNudge(): Boolean {
        nudgeGate?.await()
        return (!nudgeConsumed).also { nudgeConsumed = true }
    }

    var firstLogLineShown = false

    override suspend fun consumeFirstLogLine(): Boolean = (!firstLogLineShown).also { firstLogLineShown = true }

    var starterOfferShown = false

    /** Set to hold `consumeStarterPackOffer` until the test completes it. */
    var starterOfferGate: CompletableDeferred<Unit>? = null

    override suspend fun isStarterPackOfferDue(): Boolean = firstLogLineShown && !starterOfferShown

    override suspend fun consumeStarterPackOffer(): Boolean {
        val due = isStarterPackOfferDue()
        if (due) starterOfferShown = true
        starterOfferGate?.await()
        return due
    }

    override suspend fun clearUserScoped(): AppResult<Unit> {
        userScopedClears++
        nudgeConsumed = false
        firstLogLineShown = false
        starterOfferShown = false
        clearError?.let { return AppResult.Failure(it) }
        lastVisibility = null
        return AppResult.Success(Unit)
    }

    val markerSounds = MutableStateFlow(true)
    var markerSoundWrites = 0

    /** Set to hold the first read of [playMarkerSounds] until the test completes it. */
    var markerSoundsGate: CompletableDeferred<Unit>? = null

    override val playMarkerSounds: Flow<Boolean> = flow {
        markerSoundsGate?.await()
        emitAll(markerSounds)
    }

    var markerSoundWriteFails = false

    override suspend fun setPlayMarkerSounds(enabled: Boolean): AppResult<Unit> {
        markerSoundWrites++
        if (markerSoundWriteFails) return AppResult.Failure(AppError.Unknown)
        markerSounds.value = enabled
        return AppResult.Success(Unit)
    }

    val consent = MutableStateFlow(TelemetryConsent.UNDECIDED)
    var consentWriteFails = false
    var consentWrites = 0

    /** Set to hold the first read of [telemetryConsent] until the test completes it. */
    var consentGate: CompletableDeferred<Unit>? = null

    override val telemetryConsent: Flow<TelemetryConsent> = flow {
        consentGate?.await()
        emitAll(consent)
    }

    override suspend fun setTelemetryConsent(granted: Boolean): AppResult<Unit> {
        consentWrites++
        if (consentWriteFails) return AppResult.Failure(AppError.Unknown)
        consent.value = if (granted) TelemetryConsent.GRANTED else TelemetryConsent.DENIED
        return AppResult.Success(Unit)
    }

    val blocked = MutableStateFlow(false)
    override val ageGateBlocked: Flow<Boolean> = blocked

    var mapVisited = false
    var mapHintShown = false

    override suspend fun consumeFirstMapVisit(): Boolean = (!mapVisited).also { mapVisited = true }

    override suspend fun isMapHintDue(): Boolean = !mapHintShown

    override suspend fun setMapHintShown(): AppResult<Unit> {
        mapHintShown = true
        return AppResult.Success(Unit)
    }

    var ageQuestionAsked = false

    override suspend fun consumeAgeQuestion(): Boolean = (!ageQuestionAsked).also { ageQuestionAsked = true }

    var blockWriteFails = false

    override suspend fun blockAgeGate(): AppResult<Unit> {
        if (blockWriteFails) return AppResult.Failure(AppError.Unknown)
        blocked.value = true
        return AppResult.Success(Unit)
    }
}
