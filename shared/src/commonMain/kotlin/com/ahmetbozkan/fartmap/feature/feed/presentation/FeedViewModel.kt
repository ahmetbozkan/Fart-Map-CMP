package com.ahmetbozkan.fartmap.feature.feed.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.core.platform.isPaidBundledSound
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.AuthorName
import com.ahmetbozkan.fartmap.core.presentation.fart.distanceFrom
import com.ahmetbozkan.fartmap.feature.feed.domain.FeedItem
import com.ahmetbozkan.fartmap.feature.feed.domain.FeedPage
import com.ahmetbozkan.fartmap.feature.feed.domain.LoadFeed
import com.ahmetbozkan.fartmap.feature.feed.domain.NearbyArea
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * The Feed tab (`15-feed/screens/feed.md`): Nearby and Following, newest first, in cursor pages ([LoadFeed]).
 * - The first segment is the last one used, else Following when the user follows anyone, else Nearby.
 * - Each segment loads on first view and keeps its rows; a switch back doesn't reload. Returning to the tab after
 *   [FeedState.STALE_AFTER_MS] refreshes the shown list.
 * - Nearby is centred on the device fix when location is already granted, else on the map's last camera. Location is
 *   asked for only from the "Use my location" chip.
 * - Blocked authors are hidden as the block list changes (the rules don't filter PUBLIC reads); own farts never.
 * - Nothing is read without an Active session; a new user starts clean.
 */
@Suppress("TooManyFunctions", "LongParameterList") // one screen's actions; its sources
class FeedViewModel(
    private val load: LoadFeed,
    sessions: SessionRepository,
    private val location: LocationProvider,
    private val lastCamera: LastMapCamera,
    private val preferences: PreferencesRepository,
    private val follows: FollowRepository,
    private val profiles: ProfileRepository,
    private val safety: SafetyRepository,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val clock: Clock = Clock.System,
) : StateViewModel<FeedState, FeedAction, FeedEvent>(FeedState()) {

    private var area: NearbyArea? = null
    private var fix: DeviceLocation? = null
    private val loads = mutableMapOf<FeedSegment, Job>()
    private val nameReads = mutableListOf<Job>()

    init {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .collectLatest { uid ->
                    reset(uid)
                    if (uid != null) {
                        coroutineScope {
                            // The block list is subscribed before the first load, so a blocked author never shows
                            // while the follow counts are read; a uid change cancels both.
                            launch {
                                safety.observeBlockedUids(uid).collect { blocked ->
                                    setState {
                                        copy(blocked = blocked, selectedFart = selectedFart.unlessBlocked(blocked, uid))
                                    }
                                }
                            }
                            start(uid)
                        }
                    }
                }
        }
    }

    override fun onAction(action: FeedAction) {
        when (action) {
            is FeedAction.SegmentSelected -> select(action.segment)
            FeedAction.Shown -> refreshIfStale()
            FeedAction.Refresh -> current()?.let { refresh(it) }
            FeedAction.Retry -> current()?.let { retry(it) }
            FeedAction.LoadMore -> current()?.let { loadMore(it) }
            is FeedAction.RowTapped -> openSheet(action.fartId)
            FeedAction.UseMyLocation -> useMyLocation()
            is FeedAction.Exit -> onExit(action)
            is FeedAction.SheetAction -> onSheetAction(action)
        }
    }

    private fun onExit(action: FeedAction.Exit) {
        when (action) {
            is FeedAction.ViewOnMap -> sendEvent(FeedEvent.OpenOnMap(FartLink(action.fartId, DeepLinkOrigin.Feed)))
            is FeedAction.AuthorTapped -> if (action.uid != state.value.uid) sendEvent(FeedEvent.OpenUser(action.uid))
            FeedAction.LogFirstTapped -> sendEvent(FeedEvent.OpenLog)
            FeedAction.OpenMapTapped -> sendEvent(FeedEvent.OpenMap)
            FeedAction.FindPeopleTapped -> sendEvent(FeedEvent.FindPeople)
        }
    }

    private fun current(): FeedSegment? = state.value.segment

    private fun reset(uid: String?) {
        loads.values.forEach { it.cancel() }
        loads.clear()
        nameReads.forEach { it.cancel() }
        nameReads.clear()
        fix = null
        area = null
        setState { FeedState(uid = uid) }
    }

    private suspend fun start(uid: String) {
        val counts = withTimeoutOrNull(COUNTS_TIMEOUT) { follows.observeCounts(uid).first() }
        val followsAnyone = (counts?.following ?: 0) > 0
        val segment = preferences.feedSegment()
            ?: if (followsAnyone) FeedSegment.FOLLOWING else FeedSegment.NEARBY
        setState { copy(followsAnyone = followsAnyone, segment = segment) }
        loadFirst(segment, refreshing = false)
    }

    private fun select(segment: FeedSegment) {
        if (state.value.uid == null || segment == state.value.segment) return
        setState { copy(segment = segment) }
        viewModelScope.launch { preferences.setFeedSegment(segment) }
        val list = state.value.list(segment)
        if (list.loadedAtEpochMs == null && segment !in loads) {
            update(segment) { FeedList(phase = FeedPhase.LOADING) }
            loadFirst(segment, refreshing = false)
        } else if (list.phase != FeedPhase.LOADING) {
            trackViewed(segment)
        }
    }

    private fun refreshIfStale() {
        val segment = current() ?: return
        val loadedAt = state.value.list(segment).loadedAtEpochMs ?: return
        if (clock.now().toEpochMilliseconds() - loadedAt >= FeedState.STALE_AFTER_MS) refresh(segment)
    }

    private fun refresh(segment: FeedSegment) {
        if (segment in loads) return
        update(segment) { copy(isRefreshing = true, pageFailed = false) }
        loadFirst(segment, refreshing = true)
    }

    private fun retry(segment: FeedSegment) {
        if (state.value.list(segment).phase != FeedPhase.ERROR || segment in loads) return
        update(segment) { copy(phase = FeedPhase.LOADING, error = null) }
        loadFirst(segment, refreshing = false)
    }

    private fun loadFirst(segment: FeedSegment, refreshing: Boolean) {
        val uid = state.value.uid ?: return
        launchLoad(segment) {
            setState { copy(isOffline = !network.isOnline()) }
            // Both segments' rows get distances, so the fix is read for either (never asked for here).
            fix = if (location.permission() == LocationPermission.GRANTED) currentFix() else null
            val result = when (segment) {
                FeedSegment.NEARBY -> loadNearby()
                FeedSegment.FOLLOWING -> load.followingPage(uid, after = null, limit = FeedState.PAGE_SIZE)
            }
            when (result) {
                is AppResult.Success -> showFirst(segment, result.value)
                is AppResult.Failure -> update(segment) {
                    // A failed refresh keeps what was there; only an empty list turns into the error card.
                    if (refreshing && rows.isNotEmpty()) {
                        copy(isRefreshing = false, pageFailed = true)
                    } else {
                        FeedList(phase = FeedPhase.ERROR, error = result.error)
                    }
                }
            }
        }
    }

    private suspend fun loadNearby(): AppResult<FeedPage> {
        val camera = resolveCentre()
        return when (val started = load.nearbyStart(camera.lat, camera.lng, FeedState.PAGE_SIZE)) {
            is AppResult.Failure -> started
            is AppResult.Success -> {
                area = started.value.area
                val reach = (started.value.area.reachMeters / METERS_PER_KM).roundToInt().coerceAtLeast(1)
                setState { copy(reachKm = reach, widened = started.value.area.widened) }
                AppResult.Success(started.value.page)
            }
        }
    }

    /** The device fix read by [loadFirst] (only when already GRANTED); else the map's camera. */
    private fun resolveCentre(): MapCamera {
        val device = fix
        setState { copy(centre = if (device != null) NearbyCentre.DEVICE else NearbyCentre.MAP_CAMERA) }
        return device?.let { MapCamera(it.lat, it.lng, MapCamera.STREET_ZOOM) }
            ?: lastCamera.camera.value
            ?: MapCamera.DEFAULT
    }

    private suspend fun currentFix(): DeviceLocation? = withTimeoutOrNull(FIX_TIMEOUT) {
        location.lastKnownLocation() ?: (location.currentLocation() as? LocationLookup.Found)?.location
    }

    private fun showFirst(segment: FeedSegment, page: FeedPage) {
        val now = clock.now().toEpochMilliseconds()
        val rows = page.items.map(::row)
        update(segment) {
            FeedList(
                phase = if (rows.isEmpty()) FeedPhase.EMPTY else FeedPhase.CONTENT,
                rows = rows,
                next = page.next,
                loadedAtEpochMs = now,
            )
        }
        setState { copy(nowEpochMs = now) }
        if (segment == current()) trackViewed(segment)
        loadNames(rows)
    }

    private fun loadMore(segment: FeedSegment) {
        val list = state.value.list(segment)
        val after = list.next
        if (after == null) {
            // The footer's retry after a failed refresh of a list with no further page.
            if (list.pageFailed) refresh(segment)
            return
        }
        if (list.isLoadingMore || segment in loads) return
        update(segment) { copy(isLoadingMore = true, pageFailed = false) }
        launchLoad(segment) {
            setState { copy(isOffline = !network.isOnline()) }
            when (val result = nextPage(segment, after)) {
                is AppResult.Success -> {
                    val rows = result.value.items.map(::row)
                    update(segment) {
                        val known = this.rows.map { it.fart.id }.toSet()
                        val added = rows.filter { it.fart.id !in known }
                        copy(rows = this.rows + added, next = result.value.next, isLoadingMore = false)
                    }
                    loadNames(rows)
                }
                is AppResult.Failure -> update(segment) { copy(isLoadingMore = false, pageFailed = true) }
            }
        }
    }

    private suspend fun nextPage(segment: FeedSegment, after: OwnFartsCursor): AppResult<FeedPage> {
        val uid = state.value.uid ?: return AppResult.Success(FeedPage(emptyList(), next = null))
        return when (segment) {
            FeedSegment.NEARBY -> area?.let { load.nearbyNext(it, after, FeedState.PAGE_SIZE) }
                ?: AppResult.Success(FeedPage(emptyList(), next = null))
            FeedSegment.FOLLOWING -> load.followingPage(uid, after, FeedState.PAGE_SIZE)
        }
    }

    private fun row(item: FeedItem): FeedRow {
        val own = item.fart.authorUid == state.value.uid
        return FeedRow(item.fart, item.countsKnown, distance = if (own) null else item.fart.distanceFrom(fix))
    }

    /** Each new author's public name, read once (first snapshot, bounded); none = "Someone". */
    private fun loadNames(rows: List<FeedRow>) {
        val current = state.value
        val wanted = rows.map { it.fart.authorUid }
            .filter { it != current.uid && it !in current.names && it !in current.blocked }
            .distinct()
        if (wanted.isEmpty()) return
        setState { copy(names = names + wanted.associateWith { AuthorName.Loading }) }
        wanted.forEach { uid ->
            nameReads += viewModelScope.launch {
                val profile = withTimeoutOrNull(NAME_TIMEOUT) { profiles.observePublicProfile(uid).first() }
                val name = profile?.displayName?.trim()?.takeIf { it.isNotEmpty() }
                val label = name?.let { AuthorName.Known(it, isSupporter = profile.isSupporter) } ?: AuthorName.Unknown
                setState { copy(names = names + (uid to label)) }
            }
        }
    }

    private fun useMyLocation() {
        viewModelScope.launch {
            val granted = when (location.permission()) {
                LocationPermission.GRANTED -> true
                LocationPermission.BLOCKED -> {
                    // The OS won't ask again: its settings are the only way (the user tapped for this).
                    location.openAppSettings()
                    false
                }
                else -> location.requestPermission() == LocationPermission.GRANTED
            }
            if (granted) {
                setState { copy(nearby = FeedList(phase = FeedPhase.LOADING)) }
                loads.remove(FeedSegment.NEARBY)?.cancel()
                loadFirst(FeedSegment.NEARBY, refreshing = false)
            }
        }
    }

    private fun openSheet(fartId: String) {
        val segment = current() ?: return
        val fart = state.value.visibleRows(segment).firstOrNull { it.fart.id == fartId }?.fart ?: return
        setState { copy(selectedFart = fart, nowEpochMs = clock.now().toEpochMilliseconds()) }
        val isOwn = fart.authorUid == state.value.uid
        analytics.track(AnalyticsEvent.MarkerOpened(isOwn = isOwn, source = AnalyticsEvent.MarkerSource.FEED))
    }

    private fun onSheetAction(action: FeedAction.SheetAction) {
        when (action) {
            FeedAction.DetailDismissed -> setState { copy(selectedFart = null, pendingDeleteId = null) }
            FeedAction.DismissDelete -> setState { copy(pendingDeleteId = null) }
            FeedAction.RequestDeleteFromDetail -> {
                val current = state.value
                val fart = current.selectedFart ?: return
                if (fart.authorUid == current.uid) setState { copy(pendingDeleteId = fart.id) }
            }
            FeedAction.ConfirmDelete -> {
                val id = state.value.pendingDeleteId ?: return
                setState {
                    copy(
                        pendingDeleteId = null,
                        selectedFart = null,
                        nearby = nearby.without(id),
                        following = following.without(id),
                    )
                }
                sendEvent(FeedEvent.DeleteFart(id))
            }
            FeedAction.PlaySoundTapped -> state.value.selectedFart?.soundId?.takeIf(::hasBundledSound)?.let {
                sendEvent(FeedEvent.PlaySound(it))
                analytics.track(AnalyticsEvent.SoundPlayed(AnalyticsEvent.SoundTrigger.BUTTON, isPaidBundledSound(it)))
            }
            FeedAction.SheetExpanded -> state.value.selectedFart?.let { fart ->
                analytics.track(AnalyticsEvent.FartExpanded(fart.authorUid == state.value.uid, fart.isOfficial))
            }
        }
    }

    private fun trackViewed(segment: FeedSegment) {
        val widened = segment == FeedSegment.NEARBY && state.value.widened
        analytics.track(AnalyticsEvent.FeedSegmentViewed(segment, widened))
    }

    /**
     * Runs one segment's load as its [loads] entry: registered before it starts (so a load that never suspends can't
     * leave a finished job behind) and removed when done, unless a newer load already replaced it.
     */
    private fun launchLoad(segment: FeedSegment, body: suspend () -> Unit) {
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) { body() }
        loads[segment] = job
        job.invokeOnCompletion { if (loads[segment] === job) loads.remove(segment) }
        job.start()
    }

    private fun update(segment: FeedSegment, change: FeedList.() -> FeedList) = setState {
        when (segment) {
            FeedSegment.NEARBY -> copy(nearby = nearby.change())
            FeedSegment.FOLLOWING -> copy(following = following.change())
        }
    }

    private fun FeedList.without(fartId: String): FeedList {
        val rows = rows.filter { it.fart.id != fartId }
        val phase = if (rows.isEmpty() && phase == FeedPhase.CONTENT) FeedPhase.EMPTY else phase
        return copy(rows = rows, phase = phase)
    }

    private fun MapFart?.unlessBlocked(blocked: Set<String>, uid: String?) =
        this?.takeUnless { it.authorUid != uid && it.authorUid in blocked }

    private companion object {
        val FIX_TIMEOUT = 5.seconds
        val COUNTS_TIMEOUT = 5.seconds
        val NAME_TIMEOUT = 5.seconds
        const val METERS_PER_KM = 1_000.0
    }
}
