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
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.domain.location.GeohashCover
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.MarkerSource
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Loads the markers of the visible area for the selected filter (STORY-01-03-03).
 * - The subscription is keyed on (filter, uid, geohash cover, retry count): a pan inside the same cover costs nothing,
 *   and a new cover, filter or user re-subscribes. A filter or user change clears the markers first, so one filter's
 *   markers never show under another.
 * - Nothing is queried before the saved filter is restored, an Active session exists and the map reported a viewport.
 * - FOLLOWERS runs no query until SOCIAL-03 (ADR-0020); the screen shows its humorous card.
 * - Only farts inside the viewport reach State: a cover cell can be larger than the view.
 *
 * "Center on me" (STORY-01-03-04, owner decision on issue #25): location is asked on the first tap, never at launch.
 * When it is already granted at start, the map moves once to the user's location, unless they moved it first.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class MapViewModel(
    private val visibleFarts: ObserveVisibleMapFarts,
    sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val analytics: AnalyticsTracker,
    private val location: LocationProvider,
    private val clock: Clock,
) : StateViewModel<MapState, MapAction, MapEvent>(MapState()) {

    private val restoredFilter = MutableStateFlow<MapFilter?>(null)
    private val area = MutableStateFlow<MapArea?>(null)
    private val attempt = MutableStateFlow(0)
    private val uid: Flow<String?> = sessions.session.map { (it as? SessionState.Active)?.uid }

    /** Everything loaded for the current subscription, before the viewport cut. */
    private var loaded: List<MapFart> = emptyList()
    private var lastSource: Pair<MapFilter, String?>? = null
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

    init {
        viewModelScope.launch { preferences.playMarkerSounds.collect { playOnTap = it } }
        viewModelScope.launch { moveToStartLocation() }
        viewModelScope.launch {
            val saved = preferences.mapFilter()
            if (restoredFilter.value == null) {
                restoredFilter.value = saved
                setState { copy(filter = saved) }
            }
        }
        viewModelScope.launch {
            combine(restoredFilter.filterNotNull(), uid, area, attempt) { filter, uid, area, attempt ->
                Subscription(filter, uid, area, attempt)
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
            is MapAction.FilterSelected -> onFilterSelected(action.filter)
            MapAction.Retry -> attempt.value += 1
            MapAction.LocateMe -> onLocateMe()
            MapAction.DismissLocationNotice -> setState { copy(locationNotice = null) }
            MapAction.OpenLocationSettings -> {
                location.openAppSettings()
                setState { copy(locationNotice = null) }
            }
            MapAction.LogFartTapped -> sendEvent(MapEvent.OpenLogFart(state.value.camera))
            is MapAction.FocusLogged -> onFocusLogged(action.logged)
            is MapAction.FocusFart -> onFocusFart(action.camera)
            is MapAction.SheetAction -> onSheetAction(action)
            is MapAction.OpenAction -> onOpenAction(action)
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
        setState { copy(openNotice = null, selectedMarkerId = null, selectedFart = null, pendingDeleteId = null) }
        openJob = viewModelScope.launch {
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
    }

    /** A user action that replaces a linked fart: its pin goes, and an open still looking it up is abandoned. */
    private fun dropOpen() {
        openJob?.cancel()
        if (pinned == null) return
        pinned = null
        setState { copy(farts = visible(loaded, viewport)) }
    }

    /**
     * Pins and selects the fart before switching the filter: the switch re-subscribes at once, and the pin is what
     * keeps the sheet through it. The filter change applies for this session only, like [onFocusLogged].
     */
    private fun showOpened(opened: FartLookup.Visible, uid: String, origin: DeepLinkOrigin) {
        val fart = opened.fart
        userMovedCamera = true
        pinned = Pinned(fart, uid)
        setState {
            copy(
                selectedMarkerId = fart.id,
                selectedFart = fart,
                pendingDeleteId = null,
                farts = visible(withPinned(loaded), viewport),
            )
        }
        val isOwn = fart.authorUid == uid
        val current = restoredFilter.value ?: state.value.filter
        val everyoneShowsIt = fart.visibility == VisibilityMode.PUBLIC && !opened.isHidden
        val target = when {
            !isOwn -> MapFilter.EVERYONE
            current == MapFilter.MINE || (current == MapFilter.EVERYONE && everyoneShowsIt) -> current
            else -> MapFilter.MINE
        }
        if (restoredFilter.value != target) {
            setState { copy(filter = target) }
            restoredFilter.value = target
        }
        sendEvent(MapEvent.MoveCamera(MapCamera(fart.lat, fart.lng, MapState.CENTER_ZOOM)))
        val source = if (origin is DeepLinkOrigin.Push) MarkerSource.PUSH else MarkerSource.LINK
        analytics.track(AnalyticsEvent.MarkerOpened(isOwn = isOwn, source = source))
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
        if (settled || (authoritative && subscription.area.covers(pin.fart))) pinned = null
    }

    private fun MapArea?.covers(fart: MapFart): Boolean = when (this) {
        null -> false
        MapArea.World -> true
        is MapArea.Cells -> Geohash.encode(fart.lat, fart.lng).let { hash -> prefixes.any { hash.startsWith(it) } }
    }

    private fun onSheetAction(action: MapAction.SheetAction) {
        when (action) {
            MapAction.ConfirmDelete -> onConfirmDelete()
            MapAction.DismissDelete, MapAction.DetailDismissed -> onDismissed(action)
            MapAction.RequestDeleteFromDetail -> onRequestDeleteFromDetail()
            MapAction.PlaySoundTapped -> onPlaySoundTapped()
        }
    }

    /** The sheet's control is an explicit request: it plays whatever the toggle says. Nothing open, nothing played. */
    private fun onPlaySoundTapped() {
        val current = state.value
        val soundId = current.selectedFart?.takeIf { it.id == current.selectedMarkerId }?.soundId ?: return
        if (hasBundledSound(soundId)) sendEvent(MapEvent.PlaySound(soundId))
    }

    /**
     * Closes the dialog and hands the delete to the route (`MapEvent.DeleteFart` → [OwnFartDeleter]), which keeps the
     * write out of this ViewModel's dependencies. Nothing is sent when no dialog is open.
     */
    private fun onConfirmDelete() {
        val id = state.value.pendingDeleteId ?: return
        dropOpen()
        // A confirmed delete also closes the sheet: the fart it showed is leaving the map (STORY-01-05-01).
        setState { copy(pendingDeleteId = null, selectedMarkerId = null, selectedFart = null) }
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
                copy(selectedMarkerId = null, selectedFart = null, pendingDeleteId = null)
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
     * Moves to the new marker's public point. When the filter can't show it (Everyone lists PUBLIC only; Followers
     * runs no query until SOCIAL-03), switches to Mine for this session without saving the preference.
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
        sendEvent(MapEvent.MoveCamera(MapCamera(logged.publicLat, logged.publicLng, MapState.CENTER_ZOOM)))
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
        if (found != null && !userMovedCamera) moveTo(found)
    }

    private fun onLocateMe() {
        if (state.value.isLocating) return
        openJob?.cancel()
        setState { copy(isLocating = true, locationNotice = null) }
        viewModelScope.launch {
            try {
                locate()
            } finally {
                setState { copy(isLocating = false) }
            }
        }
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
            is LocationLookup.Found -> moveTo(lookup.location)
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

    private fun subscribe(subscription: Subscription): Flow<MapFartsUpdate> {
        val source = subscription.filter to subscription.uid
        if (source != lastSource) {
            lastSource = source
            loaded = emptyList()
            // A fart opened from a link (STORY-01-08-04) keeps its sheet through the filter switch it caused.
            val pin = pinned?.takeIf { it.uid == subscription.uid && it.fart.id == state.value.selectedMarkerId }
            pinned = pin
            setState {
                copy(
                    farts = visible(withPinned(emptyList()), viewport),
                    selectedMarkerId = pin?.fart?.id,
                    selectedFart = pin?.fart,
                    pendingDeleteId = null,
                    status = MapDataStatus.Loading,
                    uid = subscription.uid
                )
            }
        } else if (state.value.status is MapDataStatus.Failed) {
            // Retry. A pan to a new area keeps Ready (and the offline chip) until the new result replaces it.
            setState { copy(status = MapDataStatus.Loading) }
        }
        val uid = subscription.uid
        val area = subscription.area
        return when {
            uid == null || area == null -> emptyFlow()
            subscription.filter == MapFilter.FOLLOWERS -> flowOf(
                MapFartsUpdate.Loaded(emptyList(), isFromCache = false)
            )
            else -> {
                val source = if (subscription.filter == MapFilter.MINE) MapSource.Mine(uid) else MapSource.Public
                // Farts by users the caller blocked never reach State (STORY-01-05-03); an open sheet on one closes.
                visibleFarts(MapQuery(source, area), uid)
            }
        }
    }

    private fun reduce(subscription: Subscription, update: MapFartsUpdate) {
        when (update) {
            is MapFartsUpdate.Loaded -> {
                releasePin(subscription, update)
                loaded = update.farts
                val data = withPinned(loaded)
                setState {
                    copy(
                        farts = visible(data, viewport),
                        // A fart that left the data (deleted elsewhere, filtered out) takes its sheet and dialog with it.
                        // Panning doesn't touch this: the sheet reads `loaded`, not the viewport slice.
                        selectedFart = selectedMarkerId?.let { id -> data.firstOrNull { it.id == id } },
                        selectedMarkerId = selectedMarkerId?.takeIf { id -> data.any { it.id == id } },
                        pendingDeleteId = pendingDeleteId?.takeIf { id -> data.any { it.id == id } },
                        status = MapDataStatus.Ready(update.isFromCache, update.isTruncated),
                        nowEpochMs = clock.now().toEpochMilliseconds(),
                    )
                }
                if (mapViewedPending) trackMapViewed()
            }
            is MapFartsUpdate.Failed -> setState { copy(status = MapDataStatus.Failed(update.error)) }
        }
    }

    private fun onShown() {
        if (state.value.status is MapDataStatus.Ready) trackMapViewed() else mapViewedPending = true
    }

    private fun trackMapViewed() {
        mapViewedPending = false
        val current = state.value
        analytics.track(AnalyticsEvent.MapViewed(markerCount = current.farts.size, filter = current.filter))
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
        setState {
            copy(viewport = idle.viewport, camera = idle.camera, farts = visible(withPinned(loaded), idle.viewport))
        }
        area.value = GeohashCover.cover(idle.viewport)?.let(MapArea::Cells) ?: MapArea.World
    }

    /** A tap on an id that has left State (a refresh raced the tap) is ignored: nothing to open or report. */
    private fun onMarkerTapped(markerId: String) {
        val current = state.value
        val fart = current.farts.firstOrNull { it.id == markerId } ?: return
        val isOwn = fart.authorUid == current.uid
        // Another marker replaces a fart opened from a link: its pin and any pending open go (STORY-01-08-04).
        if (pinned?.fart?.id != markerId) pinned = null
        openJob?.cancel()
        // The tap opens the detail sheet (STORY-01-05-01); delete is an action inside it, not a direct dialog.
        setState { copy(selectedMarkerId = markerId, selectedFart = fart, openNotice = null) }
        // The fart's chosen sound plays with the tap (CREATE-03.1 step 7) unless "Play sounds on tap" is off.
        val soundId = fart.soundId
        if (playOnTap && soundId != null && hasBundledSound(soundId)) sendEvent(MapEvent.PlaySound(soundId))
        analytics.track(
            AnalyticsEvent.MarkerOpened(
                isOwn = isOwn,
                source = AnalyticsEvent.MarkerSource.MAP
            ),
        )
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

    private fun visible(farts: List<MapFart>, viewport: MapViewport?): List<MapFart> =
        if (viewport == null) farts else farts.filter { viewport.contains(it.lat, it.lng) }

    private data class Subscription(val filter: MapFilter, val uid: String?, val area: MapArea?, val attempt: Int)

    /** A fart opened from a link for [uid], drawn and selected until the area data takes over (STORY-01-08-04). */
    private data class Pinned(val fart: MapFart, val uid: String)

    private companion object {
        /** How long the start move waits for a fresh fix when there is no cached one. */
        val START_FIX_TIMEOUT = 5.seconds
    }
}
