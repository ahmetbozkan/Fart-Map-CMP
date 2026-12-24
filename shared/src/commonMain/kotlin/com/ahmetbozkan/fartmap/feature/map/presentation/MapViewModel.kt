package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.fart.FartLookup
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.MapQuery
import com.ahmetbozkan.fartmap.core.domain.fart.MapSource
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.domain.location.GeohashCover
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.map.MapLayer
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountRepository
import com.ahmetbozkan.fartmap.core.domain.map.RegionCounts
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountsUpdate
import com.ahmetbozkan.fartmap.core.domain.map.RegionQuery
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.MarkerSource
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.core.platform.isPaidBundledSound
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.feature.map.domain.MarkerClustering
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.math.pow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Loads the markers of the visible area for the selected filter (STORY-01-03-03).
 * - The subscription is keyed on (filter, uid, geohash cover, retry count): a pan inside the same cover costs nothing,
 *   and a new cover, filter or user re-subscribes. A filter or user change clears the markers first, so one filter's
 *   markers never show under another.
 * - Nothing is queried before the saved filter is restored, an Active session exists and the map reported a viewport.
 * - FOLLOWERS (the Friends tab, follow-graph chunk 5) reads the caller's Friends list at every zoom, like MINE. Its
 *   copies carry no reaction counts, so an open friend fart takes its counts from the live doc ([liveCounts]).
 * - Only farts inside the viewport reach State: a cover cell can be larger than the view.
 *
 * "Center on me" (STORY-01-03-04, owner decision on issue #25): location is asked on the first tap, never at launch,
 * and only after the primer sheet (`screens/map.md`): while the OS may still ask, a tap shows the primer, and "Sure"
 * leads to the OS prompt. When it is already granted at start, the map moves once to the user's location, unless they
 * moved it first.
 *
 * Zoom (explore-map chunk 4): from [MapLayer.FARTS_MIN_ZOOM] in, the loaded farts, clustered in one shared pass;
 * below it under Global, the server-kept regional counts of the last 7 days instead (no fart query then). Tapping a
 * cluster or a region bubble zooms into it.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
@Suppress("LongParameterList") // one dependency per collaborator the screen really has (HUD, regions, location)
class MapViewModel(
    private val visibleFarts: ObserveVisibleMapFarts,
    sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val analytics: AnalyticsTracker,
    private val location: LocationProvider,
    private val clock: Clock,
    private val regionCounts: RegionCountRepository,
    private val userStats: UserStatsRepository,
    private val profiles: ProfileRepository,
    private val follows: FollowRepository,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<MapState, MapAction, MapEvent>(MapState()) {

    private val restoredFilter = MutableStateFlow<MapFilter?>(null)
    private val view = MutableStateFlow<Pair<MapViewport, MapCamera>?>(null)
    private val attempt = MutableStateFlow(0)
    private val uid: Flow<String?> = sessions.session.map { (it as? SessionState.Active)?.uid }

    /** Everything loaded for the current subscription, before the viewport cut. */
    private var loaded: List<MapFart> = emptyList()
    private var lastSource: Pair<MapFilter, String?>? = null
    private var lastLayer: MapLayer = MapLayer.FARTS

    /** "Sure" on the primer this session: later taps go straight to the OS (which may still ask on Android). */
    private var primerAccepted = false
    private var mapViewedPending = false

    /** The first camera the map reported; one clearly away from it (and from State's) later means the user moved. */
    private var firstCamera: MapCamera? = null
    private var userMovedCamera = false

    /** A BLOCKED request result this session: later taps show the notice without asking the OS again. */
    private var blockedThisSession = false

    /**
     * "Play sounds on tap" (STORY-01-05-04), kept current from preferences so a tap decides at once. Off until the
     * stored value arrives: a tap in those first milliseconds is silent rather than loud against the user's choice.
     */
    private var playOnTap = false

    /** The fart a push or link opened, while the area data doesn't have it yet (STORY-01-08-04). */
    private var pinned: Pinned? = null
    private var openJob: Job? = null
    private var offlineJob: Job? = null
    private var dropJob: Job? = null

    /** The open Friends fart as read live (its reaction counts), until another fart opens; see [withLiveCounts]. */
    private var liveCounts: MapFart? = null
    private var liveJob: Job? = null

    init {
        viewModelScope.launch { preferences.playMarkerSounds.collect { playOnTap = it } }
        viewModelScope.launch { moveToStartLocation() }
        viewModelScope.launch { observeHud() }
        viewModelScope.launch { observeFollowing() }
        viewModelScope.launch {
            // The last tab the user picked, Friends included (follow-graph decision 9).
            val saved = preferences.mapFilter()
            if (restoredFilter.value == null) {
                restoredFilter.value = saved
                setState { copy(filter = saved) }
            }
        }
        viewModelScope.launch {
            combine(restoredFilter.filterNotNull(), uid, view, attempt) { filter, uid, view, attempt ->
                Subscription(
                    filter,
                    uid,
                    view?.let { (viewport, camera) -> targetFor(viewport, camera, filter) },
                    attempt
                )
            }
                .distinctUntilChanged()
                // Tagged with its subscription, so a result knows which area and user it answers (pin release).
                .flatMapLatest { subscription -> subscribe(subscription).map { subscription to it } }
                .collect { (subscription, update) -> reduce(subscription, update) }
        }
    }

    override fun onAction(action: MapAction) {
        when (action) {
            MapAction.Shown -> onShown()
            is MapAction.CameraIdle -> onCameraIdle(action)
            is MapAction.MarkerTapped -> onMarkerTapped(action.markerId)
            is MapAction.CarouselCardTapped -> onCarouselCardTapped(action.fartId)
            is MapAction.FilterSelected -> onFilterSelected(action.filter)
            MapAction.Retry -> attempt.value += 1
            is MapAction.LocationAction -> onLocationAction(action)
            is MapAction.HudAction -> onHudAction(action)
            MapAction.LogFartTapped -> sendEvent(MapEvent.OpenLogFart)
            is MapAction.HandOffAction -> onHandOffAction(action)
            is MapAction.SheetAction -> onSheetAction(action)
            is MapAction.OpenAction -> onOpenAction(action)
            is MapAction.FriendsAction -> onFriendsAction(action)
        }
    }

    private fun onHandOffAction(action: MapAction.HandOffAction) {
        when (action) {
            is MapAction.FocusLogged -> onFocusLogged(action.logged)
            MapAction.DropLanded -> setState { copy(dropping = null) }
            is MapAction.FocusFart -> onFocusFart(action.camera)
        }
    }

    private fun onHudAction(action: MapAction.HudAction) {
        when (action) {
            MapAction.AvatarTapped -> sendEvent(MapEvent.OpenProfile)
            MapAction.SettingsTapped -> sendEvent(MapEvent.OpenSettings)
        }
    }

    private fun onLocationAction(action: MapAction.LocationAction) {
        when (action) {
            MapAction.LocateMe -> onLocateMe()
            MapAction.PrimerAccepted -> onPrimerAccepted()
            MapAction.PrimerDismissed -> setState { copy(showLocationPrimer = false) }
            MapAction.DismissLocationNotice -> setState { copy(locationNotice = null) }
            MapAction.OpenLocationSettings -> {
                location.openAppSettings()
                setState { copy(locationNotice = null) }
            }
        }
    }

    private fun onOpenAction(action: MapAction.OpenAction) {
        when (action) {
            is MapAction.OpenFart -> onOpenFart(action.link)
            MapAction.DismissOpenNotice -> setState { copy(openNotice = null) }
        }
    }

    /**
     * A push or `fartmap://` link (STORY-01-08-04): looks the fart up with the map's eligibility, then centres on it
     * with its sheet open, or shows one notice for anything it can't show. A push counts as opened whatever the
     * outcome. No sound plays: a link opening at a cold start shouldn't surprise anyone.
     */
    private fun onOpenFart(link: FartLink) {
        (link.origin as? DeepLinkOrigin.Push)?.let { analytics.track(AnalyticsEvent.NotificationOpened(it.type)) }
        // A new link replaces whatever is open, so an "unavailable" notice never sits behind an older sheet.
        dropOpen()
        setState {
            copy(openNotice = null, selectedMarkerId = null, selectedFart = null, pendingDeleteId = null)
                .copy(isOpeningFart = true).showing(withPinned(loaded))
        }
        val job = viewModelScope.launch {
            val signedIn = withTimeoutOrNull(ObserveVisibleMapFarts.LOOKUP_TIMEOUT) { uid.filterNotNull().first() }
            if (signedIn == null) {
                setState { copy(openNotice = OpenNotice.FAILED) }
                return@launch
            }
            val result = visibleFarts.lookUp(link.fartId, signedIn)
            // The saved filter first: an open decides whether to leave it, and its restore must not be skipped.
            restoredFilter.filterNotNull().first()
            // The account changed during the lookup: its answer was for someone else.
            if (uid.first() != signedIn) return@launch
            when (result) {
                is FartLookup.Visible -> showOpened(result, signedIn, link.origin)
                FartLookup.Unavailable -> setState { copy(openNotice = OpenNotice.UNAVAILABLE) }
                is FartLookup.Failed -> setState { copy(openNotice = OpenNotice.FAILED) }
            }
        }
        openJob = job
        // However it ended, also cancelled; a newer open keeps its own mark.
        job.invokeOnCompletion { if (openJob === job) setState { copy(isOpeningFart = false) } }
    }

    /** A user action that replaces a linked fart: its pin goes, and an open still looking it up is abandoned. */
    private fun dropOpen() {
        openJob?.cancel()
        if (pinned == null) return
        pinned = null
        setState { showing(loaded) }
    }

    /**
     * Pins and selects the fart before switching the filter: the switch re-subscribes at once, and the pin is what
     * keeps the sheet through it. The filter change applies for this session only, like [onFocusLogged].
     */
    private fun showOpened(opened: FartLookup.Visible, uid: String, origin: DeepLinkOrigin) {
        val fart = opened.fart
        userMovedCamera = true
        pinned = Pinned(fart, uid)
        liveJob?.cancel()
        liveCounts = null
        setState {
            copy(
                selectedMarkerId = fart.id,
                selectedFart = fart,
                pendingDeleteId = null,
            ).showing(withPinned(loaded))
        }
        val isOwn = fart.authorUid == uid
        val target = filterShowing(opened, isOwn)
        // The lookup read the live doc: its counts outlive the Friends copy (no counts) that replaces the pin.
        if (target == MapFilter.FOLLOWERS) liveCounts = fart
        if (restoredFilter.value != target) {
            setState { copy(filter = target) }
            restoredFilter.value = target
        }
        sendEvent(MapEvent.MoveCamera(MapCamera(fart.lat, fart.lng, MapState.CENTER_ZOOM)))
        val source = when (origin) {
            is DeepLinkOrigin.Push -> MarkerSource.PUSH
            DeepLinkOrigin.Link -> MarkerSource.LINK
            DeepLinkOrigin.LoggedCard -> MarkerSource.LOGGED_CARD
            DeepLinkOrigin.Profile -> MarkerSource.PROFILE
            DeepLinkOrigin.UserProfile -> MarkerSource.USER_PROFILE
            DeepLinkOrigin.Feed -> MarkerSource.FEED
        }
        analytics.track(AnalyticsEvent.MarkerOpened(isOwn = isOwn, source = source))
    }

    /**
     * The tab that shows an opened fart: someone else's followers-only fart only shows under Friends (follow-graph
     * chunk 5), their public one under Global; the user's own stays under My, or Global when it shows there.
     */
    private fun filterShowing(opened: FartLookup.Visible, isOwn: Boolean): MapFilter {
        val fart = opened.fart
        val current = restoredFilter.value ?: state.value.filter
        val everyoneShowsIt = fart.visibility == VisibilityMode.PUBLIC && !opened.isHidden
        return when {
            !isOwn && fart.visibility == VisibilityMode.FOLLOWERS -> MapFilter.FOLLOWERS
            !isOwn -> MapFilter.EVERYONE
            current == MapFilter.MINE || (current == MapFilter.EVERYONE && everyoneShowsIt) -> current
            else -> MapFilter.MINE
        }
    }

    /** [list] plus the pinned fart while the loaded data doesn't have it yet. */
    private fun withPinned(list: List<MapFart>): List<MapFart> {
        val pin = pinned?.fart ?: return list
        return if (list.any { it.id == pin.id }) list else list + pin
    }

    /**
     * Releases the pin once the data takes over: the fart is in [update], its author is blocked (MOD-01), or an
     * authoritative result (server, not truncated) for an area covering its point doesn't have it, in which case its
     * sheet closes like any fart that leaves the data.
     */
    private fun releasePin(subscription: Subscription, update: MapFartsUpdate.Loaded) {
        val pin = pinned ?: return
        // In the data now, or by an author who is now blocked: either way the loaded data decides.
        val settled = update.farts.any { it.id == pin.fart.id } ||
            visibleFarts.isKnownBlocked(pin.fart.authorUid, pin.uid)
        val authoritative = !update.isFromCache && !update.isTruncated && subscription.uid == pin.uid
        if (settled || (authoritative && subscription.target.covers(pin.fart))) pinned = null
    }

    private fun Target?.covers(fart: MapFart): Boolean = this?.layer == MapLayer.FARTS && area.covers(fart)

    private fun onSheetAction(action: MapAction.SheetAction) {
        when (action) {
            MapAction.ConfirmDelete -> onConfirmDelete()
            MapAction.DismissDelete, MapAction.DetailDismissed -> onDismissed(action)
            MapAction.RequestDeleteFromDetail -> onRequestDeleteFromDetail()
            MapAction.PlaySoundTapped -> onPlaySoundTapped()
            MapAction.SheetExpanded -> state.value.selectedFart?.let { fart ->
                analytics.track(AnalyticsEvent.FartExpanded(fart.authorUid == state.value.uid, fart.isOfficial))
            }
            MapAction.MapTapped -> if (state.value.selectedMarkerId != null) onDismissed(MapAction.DetailDismissed)
        }
    }

    /** The sheet's control is an explicit request: it plays whatever the toggle says. Nothing open, nothing played. */
    private fun onPlaySoundTapped() {
        val current = state.value
        val soundId = current.selectedFart?.takeIf { it.id == current.selectedMarkerId }?.soundId ?: return
        if (hasBundledSound(soundId)) playSound(soundId, AnalyticsEvent.SoundTrigger.BUTTON)
    }

    private fun playSound(soundId: String, trigger: AnalyticsEvent.SoundTrigger) {
        sendEvent(MapEvent.PlaySound(soundId))
        analytics.track(AnalyticsEvent.SoundPlayed(trigger, isPaidBundledSound(soundId)))
    }

    /**
     * Closes the dialog and hands the delete to the route (`MapEvent.DeleteFart` → [OwnFartDeleter]), which keeps the
     * write out of this ViewModel's dependencies. Nothing is sent when no dialog is open.
     */
    private fun onConfirmDelete() {
        val id = state.value.pendingDeleteId ?: return
        dropOpen()
        // A confirmed delete also closes the sheet: the fart it showed is leaving the map (STORY-01-05-01).
        setState {
            copy(pendingDeleteId = null, selectedMarkerId = null, selectedFart = null).showing(withPinned(loaded))
        }
        sendEvent(MapEvent.DeleteFart(id))
    }

    /**
     * Closing the delete dialog keeps the sheet under it; closing the sheet also drops a dialog over it, so no
     * confirmation outlives the fart's sheet.
     */
    private fun onDismissed(action: MapAction) {
        if (action == MapAction.DetailDismissed) dropOpen()
        setState {
            if (action == MapAction.DetailDismissed) {
                // The closed fart may rejoin its cluster: it was kept apart only while open.
                copy(selectedMarkerId = null, selectedFart = null, pendingDeleteId = null).showing(withPinned(loaded))
            } else {
                copy(pendingDeleteId = null)
            }
        }
    }

    /** Only the user's own open fart can be deleted from its sheet; anything else is ignored. */
    private fun onRequestDeleteFromDetail() {
        // The open fart comes from `selectedFart`, not the viewport slice: a pan must not disable the sheet's Delete.
        val current = state.value
        val fart = current.selectedFart?.takeIf { it.id == current.selectedMarkerId } ?: return
        if (current.uid == fart.authorUid) setState { copy(pendingDeleteId = fart.id) }
    }

    /**
     * Moves to the new marker's public point. When the filter can't show it (Everyone lists PUBLIC only; Friends never
     * shows the user's own farts), switches to Mine for this session without saving the preference.
     */
    private fun onFocusLogged(logged: LoggedFart) {
        openJob?.cancel()
        userMovedCamera = true
        val filter = restoredFilter.value ?: state.value.filter
        val hidden = filter == MapFilter.FOLLOWERS ||
            (filter == MapFilter.EVERYONE && logged.visibility != VisibilityMode.PUBLIC)
        if (hidden) {
            setState { copy(filter = MapFilter.MINE) }
            restoredFilter.value = MapFilter.MINE
        }
        val target = MapCamera(logged.publicLat, logged.publicLng, MapState.CENTER_ZOOM)
        sendEvent(MapEvent.MoveCamera(target))
        watchDrop(logged, target)
    }

    /**
     * The marker drop (logged-confirmation decision 1): once the camera rests on the new fart and its marker is among
     * the drawn singles, the overlay drops it in at the map's centre. Not within [DROP_WAIT] (a slow first answer, a
     * cluster, the user panned away): no drop, the marker just appears.
     */
    private fun watchDrop(logged: LoggedFart, target: MapCamera) {
        dropJob?.cancel()
        val start = clock.now()
        setState { copy(dropping = null) }
        dropJob = viewModelScope.launch {
            withTimeoutOrNull(DROP_WAIT) {
                state.first { s -> s.camera.isNear(target) && s.clustered.singles.any { it.id == logged.fartId } }
            } ?: return@launch
            val drop = DroppingFart(logged.fartId, logged.avatarId, logged.flavorStep, pending = logged.queuedOffline)
            setState { copy(dropping = drop) }
            val waited = (clock.now() - start).inWholeMilliseconds
            analytics.track(AnalyticsEvent.MarkerAppeared(AnalyticsEvent.DelayBucket.of(waited), logged.queuedOffline))
            // The overlay normally hands back on landing; if it never draws (tab left, adjust mode), the real marker
            // returns anyway, and a later visit never replays a stale drop.
            delay(DROP_LIFETIME)
            setState { if (dropping?.fartId == drop.fartId) copy(dropping = null) else this }
        }
    }

    /**
     * "View on Map" from the Social tab: centers on the fart. Social lists PUBLIC farts only, and Everyone is the one
     * filter that shows all of them, so Mine/Followers switch to it for this session without saving.
     */
    private fun onFocusFart(camera: MapCamera) {
        openJob?.cancel()
        userMovedCamera = true
        if ((restoredFilter.value ?: state.value.filter) != MapFilter.EVERYONE) {
            setState { copy(filter = MapFilter.EVERYONE) }
            restoredFilter.value = MapFilter.EVERYONE
        }
        sendEvent(MapEvent.MoveCamera(camera))
    }

    private suspend fun moveToStartLocation() {
        if (location.permission() != LocationPermission.GRANTED) return
        val found = location.lastKnownLocation()
            ?: withTimeoutOrNull(START_FIX_TIMEOUT) { (location.currentLocation() as? LocationLookup.Found)?.location }
        // A pushed or linked fart still being looked up decides first: it moves the map if it opens, and a notice
        // leaves the start move to happen as usual (STORY-01-08-04).
        while (openJob?.isActive == true) openJob?.join()
        if (found != null) setState { copy(myLocation = found) }
        if (found != null && !userMovedCamera) moveTo(found)
    }

    private fun onLocateMe() {
        if (state.value.isLocating || state.value.showLocationPrimer) return
        openJob?.cancel()
        setState { copy(isLocating = true, locationNotice = null) }
        viewModelScope.launch {
            try {
                if (needsPrimer()) setState { copy(showLocationPrimer = true) } else locate()
            } finally {
                setState { copy(isLocating = false) }
            }
        }
    }

    /** The primer goes before any OS prompt this session, while the OS may still ask (`screens/map.md`). */
    private suspend fun needsPrimer(): Boolean =
        !primerAccepted && !blockedThisSession && location.permission() == LocationPermission.NOT_DETERMINED

    private fun onPrimerAccepted() {
        if (!state.value.showLocationPrimer) return
        primerAccepted = true
        setState { copy(showLocationPrimer = false) }
        onLocateMe()
    }

    private suspend fun locate() {
        val current = location.permission()
        val permission = when {
            current == LocationPermission.GRANTED -> current.also { blockedThisSession = false }
            current == LocationPermission.BLOCKED || blockedThisSession -> LocationPermission.BLOCKED
            else -> location.requestPermission().also(::trackPermissionResult)
        }
        when (permission) {
            LocationPermission.GRANTED -> lookUp()
            LocationPermission.DENIED -> notify(LocationNotice.DENIED)
            LocationPermission.BLOCKED -> notify(LocationNotice.BLOCKED)
            // The request ended without a decision (Android Activity recreated): nothing to say, tap again.
            LocationPermission.NOT_DETERMINED -> Unit
        }
    }

    private suspend fun lookUp() {
        when (val lookup = location.currentLocation()) {
            is LocationLookup.Found -> {
                setState { copy(myLocation = lookup.location) }
                moveTo(lookup.location)
            }
            LocationLookup.ServicesOff -> notify(LocationNotice.SERVICES_OFF)
            // Revoked between the check and the lookup: the OS may ask again next tap.
            LocationLookup.NotAllowed -> notify(LocationNotice.DENIED)
            LocationLookup.Unavailable -> notify(LocationNotice.UNAVAILABLE)
        }
    }

    private fun trackPermissionResult(result: LocationPermission) {
        val wire = when (result) {
            LocationPermission.GRANTED -> AnalyticsEvent.LocationPermissionResult.Result.GRANTED
            LocationPermission.DENIED -> AnalyticsEvent.LocationPermissionResult.Result.DENIED
            LocationPermission.BLOCKED -> AnalyticsEvent.LocationPermissionResult.Result.BLOCKED.also {
                blockedThisSession = true
            }
            LocationPermission.NOT_DETERMINED -> null
        }
        if (wire != null) analytics.track(AnalyticsEvent.LocationPermissionResult(wire))
    }

    private fun notify(notice: LocationNotice) = setState { copy(locationNotice = notice) }

    private fun moveTo(found: DeviceLocation) {
        sendEvent(MapEvent.MoveCamera(MapCamera(lat = found.lat, lng = found.lng, zoom = MapState.CENTER_ZOOM)))
    }

    private fun subscribe(subscription: Subscription): Flow<Update> {
        // A new query's cached answer gets its own grace period; an old area's can't raise the chip.
        offlineJob?.cancel()
        val source = subscription.filter to subscription.uid
        val layer = subscription.target?.layer ?: lastLayer
        if (source != lastSource) {
            lastSource = source
            lastLayer = layer
            loaded = emptyList()
            // A fart opened from a link (STORY-01-08-04) keeps its sheet through the filter switch it caused.
            val pin = pinned?.takeIf { it.uid == subscription.uid && it.fart.id == state.value.selectedMarkerId }
            pinned = pin
            setState {
                copy(
                    selectedMarkerId = pin?.fart?.id,
                    selectedFart = pin?.fart,
                    pendingDeleteId = null,
                    status = MapDataStatus.Loading,
                    showOffline = false,
                    uid = subscription.uid,
                    layer = layer,
                    regions = emptyList(),
                ).showing(withPinned(emptyList()))
            }
        } else if (layer != lastLayer) {
            // Zoomed across a layer: the other layer's markers go at once; an open sheet stays (it reads selectedFart).
            lastLayer = layer
            if (layer != MapLayer.FARTS) loaded = emptyList()
            setState {
                copy(layer = layer, regions = emptyList(), status = MapDataStatus.Loading, showOffline = false)
                    .showing(withPinned(loaded))
            }
        } else if (state.value.status is MapDataStatus.Failed) {
            // Retry. A pan to a new area keeps Ready (and the offline chip) until the new result replaces it.
            setState { copy(status = MapDataStatus.Loading, showOffline = false) }
        }
        val uid = subscription.uid
        val target = subscription.target
        val level = target?.layer?.regionLevel
        return when {
            uid == null || target == null -> emptyFlow()
            level != null -> regionCounts.observeRegionCounts(RegionQuery(level, target.area)).map(Update::Regions)
            else -> {
                val source = when (subscription.filter) {
                    MapFilter.MINE -> MapSource.Mine(uid)
                    MapFilter.FOLLOWERS -> MapSource.Friends(uid)
                    MapFilter.EVERYONE -> MapSource.Public
                }
                // Farts by users the caller blocked never reach State (STORY-01-05-03); an open sheet on one closes.
                visibleFarts(MapQuery(source, target.area), uid).map(Update::Farts)
            }
        }
    }

    private fun reduce(subscription: Subscription, update: Update) {
        when (update) {
            is Update.Farts -> reduceFarts(subscription, update.update)
            is Update.Regions -> reduceRegions(update.update)
        }
    }

    private fun reduceFarts(subscription: Subscription, update: MapFartsUpdate) {
        when (update) {
            is MapFartsUpdate.Loaded -> {
                releasePin(subscription, update)
                loaded = update.farts
                val data = withPinned(loaded)
                setState {
                    copy(
                        // A fart that left the data (deleted elsewhere, filtered out) takes its sheet and dialog with it.
                        // Panning doesn't touch this: the sheet reads `loaded`, not the viewport slice.
                        selectedFart = selectedMarkerId?.let { id -> data.firstOrNull { it.id == id } }
                            ?.withLiveCounts(),
                        selectedMarkerId = selectedMarkerId?.takeIf { id -> data.any { it.id == id } },
                        pendingDeleteId = pendingDeleteId?.takeIf { id -> data.any { it.id == id } },
                        status = MapDataStatus.Ready(update.isFromCache, update.isTruncated),
                        nowEpochMs = clock.now().toEpochMilliseconds(),
                    ).showing(data)
                }
                noteSource(update.isFromCache)
                if (mapViewedPending) trackMapViewed()
            }
            is MapFartsUpdate.Failed -> failed(update.error)
        }
    }

    /** The error card replaces the offline chip; a pending chip never fires over it. */
    private fun failed(error: AppError) {
        offlineJob?.cancel()
        setState { copy(status = MapDataStatus.Failed(error), showOffline = false) }
    }

    /** A server answer hides the offline chip at once; a cached one shows it only if no server answer follows. */
    private fun noteSource(isFromCache: Boolean) {
        if (!isFromCache) {
            offlineJob?.cancel()
            offlineJob = null
            if (state.value.showOffline) setState { copy(showOffline = false) }
            return
        }
        if (state.value.showOffline || offlineJob?.isActive == true) return
        offlineJob = viewModelScope.launch {
            delay(OFFLINE_GRACE)
            setState { copy(showOffline = true) }
        }
    }

    /** Region counts carry no truncation card: a cut-off world list only drops a few far bubbles. */
    private fun reduceRegions(update: RegionCountsUpdate) {
        when (update) {
            is RegionCountsUpdate.Loaded -> {
                val bubbles = RegionCounts.bubbles(update.counts, clock.todayIn(TimeZone.UTC))
                setState { copy(regions = bubbles, status = MapDataStatus.Ready(update.isFromCache)) }
                noteSource(update.isFromCache)
                if (mapViewedPending) trackMapViewed()
            }
            is RegionCountsUpdate.Failed -> failed(update.error)
        }
    }

    /** The HUD's avatar and farts-logged total for the signed-in user; both reset when the account changes. */
    private suspend fun observeHud() {
        uid.distinctUntilChanged()
            .flatMapLatest { uid ->
                if (uid == null) {
                    flowOf(MapHud())
                } else {
                    val avatar = profiles.observePublicProfile(uid).map { it?.avatarId }.onStart { emit(null) }
                    // A failed stats listener (logged by the repository) keeps the last numbers.
                    val numbers = userStats.observeOwnStats(uid)
                        .filterIsInstance<UserStatsUpdate.Loaded>()
                        .map<UserStatsUpdate.Loaded, Pair<Int, Int>?> {
                            it.stats.fartsLogged to it.stats.displayStreak(clock.todayIn(zone))
                        }
                        .onStart { emit(null) }
                    combine(avatar, numbers) { avatarId, n -> MapHud(avatarId, n?.first, n?.second) }
                }
            }
            .distinctUntilChanged()
            .collect { hud -> setState { copy(hud = hud) } }
    }

    private fun onShown() {
        if (state.value.status is MapDataStatus.Ready) trackMapViewed() else mapViewedPending = true
    }

    private fun trackMapViewed() {
        mapViewedPending = false
        val current = state.value
        // Zoomed out, the drawn markers are the region bubbles.
        val markerCount = if (current.layer == MapLayer.FARTS) current.farts.size else current.regions.size
        analytics.track(AnalyticsEvent.MapViewed(markerCount = markerCount, filter = current.filter))
    }

    private fun onCameraIdle(idle: MapAction.CameraIdle) {
        val current = state.value
        // The first report is the baseline. Later, a recreated map (tab switch) opens at State's camera and may report
        // it a hair off; only a camera clearly away from both counts as the user moving the map.
        val first = firstCamera
        if (first == null) {
            firstCamera = idle.camera
        } else if (!idle.camera.isNear(first) && !idle.camera.isNear(current.camera)) {
            userMovedCamera = true
        }
        if (idle.viewport == current.viewport && idle.camera == current.camera) return
        setState { copy(viewport = idle.viewport, camera = idle.camera).showing(withPinned(loaded)) }
        view.value = idle.viewport to idle.camera
    }

    /**
     * A cluster or region bubble zooms into itself; a fart opens its sheet. A tap on an id that has left State (a
     * refresh raced the tap) is ignored: nothing to open or report.
     */
    private fun onMarkerTapped(markerId: String) {
        val current = state.value
        val zoomTo = current.clustered.clusters.firstOrNull { it.id == markerId }
            ?.let { MarkerClustering.zoomInto(it, current.camera, current.viewport) }
            ?: current.regions.firstOrNull { it.id == markerId }
                ?.let { MapCamera(it.lat, it.lng, MapLayer.zoomInto(it.level)) }
        if (zoomTo != null) {
            userMovedCamera = true
            sendEvent(MapEvent.MoveCamera(zoomTo))
            return
        }
        val fart = current.farts.firstOrNull { it.id == markerId } ?: return
        // Centers on the fart at the same zoom, as a carousel tap does (owner test).
        userMovedCamera = true
        sendEvent(MapEvent.MoveCamera(framed(fart, current.camera.zoom)))
        openTapped(fart, AnalyticsEvent.MarkerSource.MAP)
    }

    /**
     * A carousel card (`screens/nearby-carousel.md`): the map flies to the fart at street zoom (never out, if already
     * closer) and its sheet opens, as a marker tap would. A card whose fart left State is ignored.
     */
    private fun onCarouselCardTapped(fartId: String) {
        val current = state.value
        val fart = current.farts.firstOrNull { it.id == fartId } ?: return
        userMovedCamera = true
        sendEvent(MapEvent.MoveCamera(framed(fart, maxOf(current.camera.zoom, MapCamera.STREET_ZOOM))))
        openTapped(fart, AnalyticsEvent.MarkerSource.CAROUSEL)
    }

    /**
     * A camera at [zoom] that puts [fart] in the upper part of the screen, so the half-height sheet that opens with it
     * doesn't cover it: the center sits [SHEET_CLEARANCE] of the view's height below the fart.
     */
    private fun framed(fart: MapFart, zoom: Float): MapCamera {
        val current = state.value
        val span = current.viewport?.let { it.north - it.south } ?: 0.0
        val spanAtZoom = span / 2.0.pow((zoom - current.camera.zoom).toDouble())
        return MapCamera(fart.lat - spanAtZoom * SHEET_CLEARANCE, fart.lng, zoom)
    }

    private fun openTapped(fart: MapFart, source: AnalyticsEvent.MarkerSource) {
        // Another marker replaces a fart opened from a link: its pin and any pending open go (STORY-01-08-04).
        if (pinned?.fart?.id != fart.id) pinned = null
        openJob?.cancel()
        // The tap opens the detail sheet (STORY-01-05-01); delete is an action inside it, not a direct dialog.
        setState {
            copy(selectedMarkerId = fart.id, selectedFart = fart.withLiveCounts(), openNotice = null)
                .showing(withPinned(loaded))
        }
        readLiveCounts(fart)
        // The fart's chosen sound plays with the tap (CREATE-03.1 step 7) unless "Play sounds on tap" is off.
        val soundId = fart.soundId
        if (playOnTap && soundId != null && hasBundledSound(soundId)) {
            playSound(soundId, AnalyticsEvent.SoundTrigger.AUTO)
        }
        analytics.track(AnalyticsEvent.MarkerOpened(isOwn = fart.authorUid == state.value.uid, source = source))
    }

    /**
     * A Friends copy carries no reaction counts (DataContracts §3.5b): the sheet gets them from the live doc, read once
     * on every open (the last read shows meanwhile). The user's own farts and the other tabs need nothing.
     */
    private fun readLiveCounts(fart: MapFart) {
        liveJob?.cancel()
        if (liveCounts?.id != fart.id) liveCounts = null
        val uid = state.value.uid
        if (state.value.filter != MapFilter.FOLLOWERS || uid == null || fart.authorUid == uid) return
        liveJob = viewModelScope.launch {
            // Unavailable or failed (mostly offline): the sheet shows the copy's empty counts, a known limit noted in
            // the screen file; the lookup logs its own failures.
            val live = (visibleFarts.lookUp(fart.id, uid) as? FartLookup.Visible)?.fart ?: return@launch
            liveCounts = live
            setState {
                copy(selectedFart = selectedFart?.takeIf { it.id == live.id }?.withLiveCounts() ?: selectedFart)
            }
        }
    }

    /** Only a Friends copy takes the live counts: the other tabs' docs carry their own, kept current by listeners. */
    private fun MapFart.withLiveCounts(): MapFart {
        val live = liveCounts?.takeIf { it.id == id && state.value.filter == MapFilter.FOLLOWERS } ?: return this
        return copy(reactionCount = live.reactionCount, reactionBreakdown = live.reactionBreakdown)
    }

    /** The Friends tab's empty cards (`screens/map-friends-tab.md`). */
    private fun onFriendsAction(action: MapAction.FriendsAction) {
        when (action) {
            MapAction.FindFartersTapped -> onFilterSelected(MapFilter.EVERYONE)
            MapAction.ZoomOutTapped -> {
                val camera = state.value.camera
                userMovedCamera = true
                val zoom = (camera.zoom - FRIENDS_ZOOM_OUT_STEP).coerceAtLeast(MapCamera.MIN_ZOOM)
                sendEvent(MapEvent.MoveCamera(camera.copy(zoom = zoom)))
            }
        }
    }

    /** How many people the user follows, for the Friends tab's "no crew" card; null until it loads. */
    private suspend fun observeFollowing() {
        uid.distinctUntilChanged()
            // Null first on every account switch, so one account's count never drives another's empty card.
            .flatMapLatest { uid ->
                uid?.let { follows.observeCounts(it).map<FollowCounts, Int?> { c -> c.following }.onStart { emit(null) } }
                    ?: flowOf(null)
            }
            .distinctUntilChanged()
            .collect { following -> setState { copy(followingCount = following) } }
    }

    private fun onFilterSelected(filter: MapFilter) {
        if (filter == restoredFilter.value) return
        // The user's own choice wins over a linked fart's pin: the sheet closes with the old filter's data.
        dropOpen()
        setState { copy(filter = filter) }
        restoredFilter.value = filter
        // A failed write is logged by the repository; the choice still applies for this session.
        viewModelScope.launch { preferences.setMapFilter(filter) }
    }

    /**
     * [data] as the map draws it: the farts inside the viewport (none in a region layer), clustered at the camera's
     * zoom. The open fart and official landmarks stay out of clusters.
     */
    private fun MapState.showing(data: List<MapFart>): MapState {
        val inView = when {
            layer != MapLayer.FARTS -> emptyList()
            viewport == null -> data
            else -> data.filter { viewport.contains(it.lat, it.lng) }
        }
        val selected = selectedMarkerId
        val clusters = MarkerClustering.cluster(inView, camera.zoom) { it.isOfficial || it.id == selected }
        return copy(farts = inView, clustered = clusters)
    }

    /** What a camera at rest asks for under [filter]: the layer for its zoom and the cells covering the view. */
    private fun targetFor(viewport: MapViewport, camera: MapCamera, filter: MapFilter): Target {
        val layer = MapLayer.forZoom(camera.zoom, filter)
        val level = layer.regionLevel
        val cells = if (level == null) {
            GeohashCover.cover(viewport)
        } else {
            GeohashCover.cover(viewport, maxCells = REGION_MAX_CELLS, maxPrecision = level)
        }
        return Target(layer, cells?.let(MapArea::Cells) ?: MapArea.World)
    }

    private data class Target(val layer: MapLayer, val area: MapArea)

    private data class Subscription(val filter: MapFilter, val uid: String?, val target: Target?, val attempt: Int)

    private sealed interface Update {
        data class Farts(val update: MapFartsUpdate) : Update

        data class Regions(val update: RegionCountsUpdate) : Update
    }

    /** A fart opened from a link for [uid], drawn and selected until the area data takes over (STORY-01-08-04). */
    private data class Pinned(val fart: MapFart, val uid: String)

    private companion object {
        /** "Zoom out" on the Friends tab's empty card pulls back this many zoom levels around the centre. */
        const val FRIENDS_ZOOM_OUT_STEP = 3f

        /** How long the start move waits for a fresh fix when there is no cached one. */
        val START_FIX_TIMEOUT = 5.seconds

        /** Region cover prefixes (one listener each): enough that a prefix rarely spans more than one level up. */
        const val REGION_MAX_CELLS = 16

        /** A cached answer this long without a server answer means offline (a pan's cache-first answers don't). */
        val OFFLINE_GRACE = 3.seconds

        /** How far below a tapped fart the camera centers, as a share of the view's height (the sheet's half). */
        const val SHEET_CLEARANCE = 0.22

        /** How long a log's marker drop waits for the camera to land and the marker to load. */
        val DROP_WAIT = 5.seconds
        val DROP_LIFETIME = 2.seconds
    }
}

private fun MapArea.covers(fart: MapFart): Boolean = when (this) {
    MapArea.World -> true
    is MapArea.Cells -> Geohash.encode(fart.lat, fart.lng).let { hash -> prefixes.any { hash.startsWith(it) } }
}
