package com.ahmetbozkan.fartmap.feature.social.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.NearbyQuery
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.core.platform.isPaidBundledSound
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Nearby public farts for the Social tab (STORY-01-07-07).
 * - "Nearby" is the device fix when location is already granted (never asked here), else where the map last looked,
 *   else [MapCamera.DEFAULT]. It is resolved once (start, Refresh), not tracked live.
 * - One live listener whose limit grows by a page up to [SocialState.MAX_LIMIT] ("load more").
 * - Nothing is queried without an Active session; a new user starts clean.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class SocialViewModel(
    private val visibleFarts: ObserveVisibleMapFarts,
    sessions: SessionRepository,
    private val location: LocationProvider,
    private val lastCamera: LastMapCamera,
    private val analytics: AnalyticsTracker,
    private val clock: Clock,
) : StateViewModel<SocialState, SocialAction, SocialEvent>(SocialState()) {

    /** What the listener runs for; [attempt] forces a resubscribe when the cells and limit are unchanged. */
    private data class Request(val cells: List<String>, val limit: Int, val attempt: Int)

    private val request = MutableStateFlow<Request?>(null)
    private var center: MapCamera? = null
    private var awaitingServer = false
    private val uid: Flow<String?> = sessions.session.map { (it as? SessionState.Active)?.uid }.distinctUntilChanged()

    init {
        viewModelScope.launch { resolveAndRequest(attempt = 0) }
        viewModelScope.launch {
            combine(uid, request) { uid, request -> uid to request }
                .distinctUntilChanged()
                .flatMapLatest { (uid, request) -> subscribe(uid, request) }
                .collect(::reduce)
        }
    }

    override fun onAction(action: SocialAction) {
        when (action) {
            SocialAction.Retry -> onRetry()
            SocialAction.Refresh -> onRefresh()
            SocialAction.LoadMore -> onLoadMore()
            SocialAction.LogFartTapped -> sendEvent(SocialEvent.OpenLogFart(center ?: MapCamera.DEFAULT))
            is SocialAction.CardTapped -> onCardTapped(action.fartId)
            is SocialAction.ViewOnMap -> onViewOnMap(action.fartId)
            is SocialAction.SheetAction -> onSheetAction(action)
        }
    }

    private fun onSheetAction(action: SocialAction.SheetAction) {
        when (action) {
            SocialAction.DetailDismissed -> setState { copy(selectedFart = null, pendingDeleteId = null) }
            SocialAction.DismissDelete -> setState { copy(pendingDeleteId = null) }
            SocialAction.RequestDeleteFromDetail -> onRequestDelete()
            SocialAction.ConfirmDelete -> onConfirmDelete()
            SocialAction.PlaySoundTapped ->
                state.value.selectedFart?.soundId?.takeIf(::hasBundledSound)?.let {
                    sendEvent(SocialEvent.PlaySound(it))
                    val trigger = AnalyticsEvent.SoundTrigger.BUTTON
                    analytics.track(AnalyticsEvent.SoundPlayed(trigger, isPaidBundledSound(it)))
                }
            SocialAction.SheetExpanded -> state.value.selectedFart?.let { fart ->
                analytics.track(AnalyticsEvent.FartExpanded(fart.authorUid == state.value.uid, fart.isOfficial))
            }
        }
    }

    private fun onRetry() {
        if (state.value.phase != SocialPhase.ERROR) return
        // ERROR only comes from a listener, so there is always a request.
        val current = request.value ?: return
        setState { copy(phase = SocialPhase.LOADING, error = null) }
        request.value = current.copy(attempt = current.attempt + 1)
    }

    private fun onRefresh() {
        if (state.value.isRefreshing) return
        setState { copy(isRefreshing = true) }
        viewModelScope.launch { resolveAndRequest(attempt = (request.value?.attempt ?: 0) + 1) }
    }

    private fun onLoadMore() {
        val current = state.value
        if (!current.hasMore || current.isLoadingMore) return
        setState { copy(isLoadingMore = true) }
        growLimit()
    }

    private fun growLimit() {
        val requested = request.value ?: return
        val limit = (requested.limit + SocialState.PAGE_SIZE).coerceAtMost(SocialState.MAX_LIMIT)
        request.value = requested.copy(limit = limit)
    }

    private fun onCardTapped(fartId: String) {
        val fart = state.value.farts.firstOrNull { it.id == fartId } ?: return
        setState { copy(selectedFart = fart) }
        analytics.track(
            AnalyticsEvent.MarkerOpened(
                isOwn = fart.authorUid == state.value.uid,
                source = AnalyticsEvent.MarkerSource.SOCIAL_TAB,
            ),
        )
    }

    private fun onViewOnMap(fartId: String) {
        val fart = state.value.farts.firstOrNull { it.id == fartId } ?: return
        sendEvent(SocialEvent.OpenOnMap(MapCamera(fart.lat, fart.lng, MapCamera.STREET_ZOOM)))
    }

    /** Only the user's own open fart can be deleted from its sheet. */
    private fun onRequestDelete() {
        val current = state.value
        val fart = current.selectedFart ?: return
        if (fart.authorUid == current.uid) setState { copy(pendingDeleteId = fart.id) }
    }

    private fun onConfirmDelete() {
        val id = state.value.pendingDeleteId ?: return
        setState { copy(pendingDeleteId = null, selectedFart = null) }
        sendEvent(SocialEvent.DeleteFart(id))
    }

    private suspend fun resolveAndRequest(attempt: Int) {
        val camera = resolveCenter()
        center = camera
        awaitingServer = false
        val cells = Geohash.neighbourhood(Geohash.encode(camera.lat, camera.lng))
        request.value = Request(cells, SocialState.PAGE_SIZE, attempt)
    }

    /** The device fix only when permission is already GRANTED (never asked here); else the map's camera. */
    private suspend fun resolveCenter(): MapCamera {
        val fix = if (location.permission() == LocationPermission.GRANTED) currentFix() else null
        return fix?.let { MapCamera(it.lat, it.lng, MapCamera.STREET_ZOOM) }
            ?: lastCamera.camera.value
            ?: MapCamera.DEFAULT
    }

    private suspend fun currentFix(): DeviceLocation? = withTimeoutOrNull(FIX_TIMEOUT) {
        location.lastKnownLocation() ?: (location.currentLocation() as? LocationLookup.Found)?.location
    }

    private fun subscribe(uid: String?, request: Request?): Flow<MapFartsUpdate> {
        if (uid != state.value.uid) {
            awaitingServer = false
            setState { SocialState(uid = uid) }
        }
        if (uid == null || request == null) return emptyFlow()
        return visibleFarts.nearby(NearbyQuery(request.cells, request.limit), uid)
    }

    private fun reduce(update: MapFartsUpdate) {
        when (update) {
            is MapFartsUpdate.Loaded -> {
                val limit = request.value?.limit ?: SocialState.PAGE_SIZE
                if (isNotYetAVerdict(update, limit)) return
                val now = clock.now().toEpochMilliseconds()
                setState {
                    copy(
                        phase = if (update.farts.isEmpty()) SocialPhase.EMPTY else SocialPhase.CONTENT,
                        farts = update.farts,
                        // A cached answer can be short only because the server hasn't replied: keep "load more".
                        hasMore = (update.isTruncated || (update.isFromCache && hasMore)) && limit < SocialState.MAX_LIMIT,
                        isFromCache = update.isFromCache,
                        isLoadingMore = false,
                        isRefreshing = false,
                        error = null,
                        nowEpochMs = now,
                        // A fart that left the list (blocked, deleted, hidden) takes its sheet and dialog with it.
                        selectedFart = selectedFart?.let { open -> update.farts.firstOrNull { it.id == open.id } },
                        pendingDeleteId = pendingDeleteId?.takeIf { id -> update.farts.any { it.id == id } },
                    )
                }
            }
            is MapFartsUpdate.Failed -> setState {
                copy(
                    phase = SocialPhase.ERROR,
                    farts = emptyList(),
                    hasMore = false,
                    error = update.error,
                    isLoadingMore = false,
                    isRefreshing = false,
                    selectedFart = null,
                    pendingDeleteId = null,
                )
            }
        }
    }

    /**
     * Blocked authors are filtered after the limit, so a full page of them must not read as "nobody nearby": the limit
     * grows instead. Online, the grown listener may answer from cache first; that empty answer is skipped too.
     */
    private fun isNotYetAVerdict(update: MapFartsUpdate.Loaded, limit: Int): Boolean {
        if (update.farts.isEmpty() && update.isTruncated && limit < SocialState.MAX_LIMIT) {
            awaitingServer = !update.isFromCache
            growLimit()
            return true
        }
        val skip = awaitingServer && update.isFromCache && update.farts.isEmpty()
        if (!skip) awaitingServer = false
        return skip
    }

    private companion object {
        val FIX_TIMEOUT = 5.seconds
    }
}
