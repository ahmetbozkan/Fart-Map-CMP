package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartCard
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.MapHudBar
import com.ahmetbozkan.fartmap.core.design.components.MarkerDrop
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.SegmentedControl
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.design.components.withState
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.map.MapLayer
import com.ahmetbozkan.fartmap.core.domain.map.RegionBubble
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.core.platform.MapMarker
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.platform.StaticMapHost
import com.ahmetbozkan.fartmap.core.presentation.fart.DeleteFartDialog
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyAction
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyState
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSheetHost
import com.ahmetbozkan.fartmap.core.presentation.fart.OwnFartDeleter
import com.ahmetbozkan.fartmap.feature.map.domain.Clustered
import com.ahmetbozkan.fartmap.feature.map.domain.FartCluster
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_cluster_description
import com.ahmetbozkan.fartmap.resources.component_you_are_here
import com.ahmetbozkan.fartmap.resources.map_be_first_action
import com.ahmetbozkan.fartmap.resources.map_be_first_body
import com.ahmetbozkan.fartmap.resources.map_be_first_title
import com.ahmetbozkan.fartmap.resources.map_crew_elsewhere_action
import com.ahmetbozkan.fartmap.resources.map_crew_elsewhere_body
import com.ahmetbozkan.fartmap.resources.map_crew_elsewhere_title
import com.ahmetbozkan.fartmap.resources.map_error_title
import com.ahmetbozkan.fartmap.resources.map_filter_everyone
import com.ahmetbozkan.fartmap.resources.map_filter_followers
import com.ahmetbozkan.fartmap.resources.map_filter_label
import com.ahmetbozkan.fartmap.resources.map_filter_mine
import com.ahmetbozkan.fartmap.resources.map_hud_total_unknown
import com.ahmetbozkan.fartmap.resources.map_loading
import com.ahmetbozkan.fartmap.resources.map_locate_me
import com.ahmetbozkan.fartmap.resources.map_locating
import com.ahmetbozkan.fartmap.resources.map_location_blocked_body
import com.ahmetbozkan.fartmap.resources.map_location_blocked_title
import com.ahmetbozkan.fartmap.resources.map_location_denied_body
import com.ahmetbozkan.fartmap.resources.map_location_denied_title
import com.ahmetbozkan.fartmap.resources.map_location_dismiss
import com.ahmetbozkan.fartmap.resources.map_location_off_body
import com.ahmetbozkan.fartmap.resources.map_location_off_title
import com.ahmetbozkan.fartmap.resources.map_location_open_settings
import com.ahmetbozkan.fartmap.resources.map_location_unavailable_body
import com.ahmetbozkan.fartmap.resources.map_location_unavailable_title
import com.ahmetbozkan.fartmap.resources.map_marker_posting
import com.ahmetbozkan.fartmap.resources.map_no_crew_action
import com.ahmetbozkan.fartmap.resources.map_no_crew_body
import com.ahmetbozkan.fartmap.resources.map_no_crew_title
import com.ahmetbozkan.fartmap.resources.map_official_tag
import com.ahmetbozkan.fartmap.resources.map_offline
import com.ahmetbozkan.fartmap.resources.map_open_dismiss
import com.ahmetbozkan.fartmap.resources.map_open_failed_body
import com.ahmetbozkan.fartmap.resources.map_open_failed_title
import com.ahmetbozkan.fartmap.resources.map_open_unavailable_body
import com.ahmetbozkan.fartmap.resources.map_open_unavailable_title
import com.ahmetbozkan.fartmap.resources.map_primer_accept
import com.ahmetbozkan.fartmap.resources.map_primer_body
import com.ahmetbozkan.fartmap.resources.map_primer_later
import com.ahmetbozkan.fartmap.resources.map_primer_title
import com.ahmetbozkan.fartmap.resources.map_region_description
import com.ahmetbozkan.fartmap.resources.map_truncated_body
import com.ahmetbozkan.fartmap.resources.map_truncated_title
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.state_retry
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Map tab, the launch screen (MAP-01, `screens/map.md`): the native map via [MapHost], the HUD, the My / Global
 * tabs and the data states. [onOpenProfile] and [onOpenSettings] are the HUD's avatar and settings (the shell owns tab
 * switching). [onOpenLogFart] opens the log sheet; [logged] is a fart the log sheet just handed off (the shell passes it
 * back once),
 * and [onLoggedConsume] tells the shell it was taken. [focus] is a camera to centre on (same hand-off,
 * [onFocusConsume]); [showEveryone] switches to the Everyone filter once (the Feed's "Find people on the map",
 * [onShowEveryoneConsume]). [openFart] is a push or `fartmap://` link to open (STORY-01-08-04; same hand-off,
 * [onOpenFartConsume]). [onCameraChange] tells when the camera starts to move and when it
 * comes to rest (the shell's idle clock and prompts).
 *
 * [leash] is the log sheet's adjust mode (`10-log-fart/screens/log-sheet.md` decision 3): the camera flies to
 * [leashStart], the map hides its HUD and farts, draws the 500 m circle and keeps its target inside it, and each camera
 * rest goes to [onLeashCamera] instead of the map's own logic. When it ends the camera returns to where it was.
 *
 * [bottomCard] is the shell's logged confirmation (`10-log-fart/screens/logged-confirmation.md`): while non-null it
 * takes the bottom slot over every map card, so the two never stack. [onMapTap] reports a tap on the map or a
 * marker (the card closes on it).
 *
 * [onOpenUser] opens the profile of a fart's author from its sheet (other-profiles screen decision 12). [returnOnClose]
 * is a fart opened from someone's profile: once its sheet has opened and closed, [onReturn] goes back there.
 *
 * [onCalmChange] tells whether nothing is open on the map ([MapState.isCalm]); false too once the map has left.
 * [onFartOpenChange] tells whether a fart's sheet is open.
 */
@Composable
fun MapRoute(
    onOpenLogFart: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    logged: LoggedFart? = null,
    onLoggedConsume: () -> Unit = {},
    focus: MapCamera? = null,
    onFocusConsume: () -> Unit = {},
    openFart: FartLink? = null,
    onOpenFartConsume: () -> Unit = {},
    onCameraChange: (isMoving: Boolean) -> Unit = {},
    onOpenStore: (String) -> Unit = {},
    leash: MapLeash? = null,
    leashStart: DeviceLocation? = null,
    onLeashCamera: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    bottomCard: (@Composable (Modifier) -> Unit)? = null,
    onMapTap: () -> Unit = {},
    onOpenUser: ((String) -> Unit)? = null,
    returnOnClose: String? = null,
    onReturn: () -> Unit = {},
    showEveryone: Boolean = false,
    onShowEveryoneConsume: () -> Unit = {},
    onCalmChange: (Boolean) -> Unit = {},
    onFartOpenChange: (Boolean) -> Unit = {},
    viewModel: MapViewModel = koinViewModel(),
    mapHost: MapHost = koinInject(),
    deleter: OwnFartDeleter = koinInject(),
    safetyViewModel: FartSafetyViewModel = koinViewModel(),
    soundPlayer: SoundPlayer = koinInject(),
    lastCamera: LastMapCamera = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val safety by safetyViewModel.state.collectAsStateWithLifecycle()
    val currentOnLoggedConsume by rememberUpdatedState(onLoggedConsume)
    val currentOnFocusConsume by rememberUpdatedState(onFocusConsume)
    val currentOnOpenFartConsume by rememberUpdatedState(onOpenFartConsume)
    // NavHost composes only the current tab, so this runs each time the Map tab is shown (map_viewed).
    LaunchedEffect(Unit) { viewModel.onAction(MapAction.Shown) }
    // Buffered: a move that arrives before the host collects (the map has no size yet) is applied when it does.
    val cameraMoves = remember(viewModel) { Channel<MapCamera>(Channel.BUFFERED) }
    MapEvents(viewModel.events, cameraMoves, deleter, soundPlayer, onOpenLogFart, onOpenProfile, onOpenSettings)
    LeashCamera(leash = leash, start = leashStart, camera = state.camera, cameraMoves = cameraMoves)
    DropStaleSafetyFlow(state.selectedFart?.id, safety.fartId) { safetyViewModel.onAction(FartSafetyAction.Dismiss) }
    ReportOpen(state, isLeashed = leash != null, onCalmChange = onCalmChange, onFartOpenChange = onFartOpenChange)
    ReturnOnSheetClose(fartId = returnOnClose, openFartId = { state.selectedFart?.id }, onReturn = onReturn)
    // The Feed's "Find people on the map" (feed screen decision 5): the Everyone filter, once.
    val currentOnShowEveryoneConsume by rememberUpdatedState(onShowEveryoneConsume)
    LaunchedEffect(showEveryone) {
        if (showEveryone) {
            viewModel.onAction(MapAction.FilterSelected(MapFilter.EVERYONE))
            currentOnShowEveryoneConsume()
        }
    }
    MapHandOffs(
        camera = state.camera,
        lastCamera = lastCamera,
        logged = logged,
        onFocusNewFart = {
            viewModel.onAction(MapAction.FocusLogged(it))
            currentOnLoggedConsume()
        },
        focus = focus,
        onFocusFart = {
            viewModel.onAction(MapAction.FocusFart(it))
            currentOnFocusConsume()
        },
        openFart = openFart,
        onOpenFart = {
            viewModel.onAction(MapAction.OpenFart(it))
            currentOnOpenFartConsume()
        },
    )
    MapScreen(
        state = state,
        mapHost = mapHost,
        onAction = { action ->
            // The shell's idle clock (idle nudge): a settled camera means the user just panned or zoomed.
            if (action is MapAction.CameraIdle) onCameraChange(false)
            viewModel.onAction(action)
        },
        modifier = modifier,
        cameraMoves = remember(cameraMoves) { cameraMoves.receiveAsFlow() },
        safety = safety,
        onSafetyAction = safetyViewModel::onAction,
        onOpenStore = onOpenStore,
        onCameraMove = { onCameraChange(true) },
        leash = leash,
        onLeashCamera = onLeashCamera,
        bottomCard = bottomCard,
        onMapTap = onMapTap,
        onOpenAuthor = onOpenUser,
    )
}

@Composable
private fun ReportOpen(
    state: MapState,
    isLeashed: Boolean,
    onCalmChange: (Boolean) -> Unit,
    onFartOpenChange: (Boolean) -> Unit,
) {
    ReportFartOpen(isOpen = state.selectedFart != null, onChange = onFartOpenChange)
    ReportCalm(isCalm = state.isCalm && !isLeashed, onChange = onCalmChange)
}

@Composable
private fun ReportCalm(isCalm: Boolean, onChange: (Boolean) -> Unit) {
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(isCalm) { currentOnChange(isCalm) }
    DisposableEffect(Unit) { onDispose { currentOnChange(false) } }
}

@Composable
private fun ReportFartOpen(isOpen: Boolean, onChange: (Boolean) -> Unit) {
    val currentOnChange by rememberUpdatedState(onChange)
    LaunchedEffect(isOpen) { currentOnChange(isOpen) }
}

/**
 * A fart opened from someone's profile (other-profiles journey decision 4): once its sheet has opened ([fartId]) and
 * then no sheet is open any more, [onReturn] takes the user back to that profile.
 */
@Composable
private fun ReturnOnSheetClose(fartId: String?, openFartId: () -> String?, onReturn: () -> Unit) {
    val currentOpenFartId by rememberUpdatedState(openFartId)
    val currentOnReturn by rememberUpdatedState(onReturn)
    LaunchedEffect(fartId) {
        if (fartId == null) return@LaunchedEffect
        snapshotFlow { currentOpenFartId() }
            .dropWhile { it != fartId }
            .first { it == null }
        currentOnReturn()
    }
}

/**
 * Adjust mode's camera: flies to [start] when a [leash] begins and back to the map's last resting [camera] when it
 * ends. The map's own camera state isn't updated while leashed (its rests go to the log sheet), so [camera] is still
 * the place to return to.
 */
@Composable
private fun LeashCamera(leash: MapLeash?, start: DeviceLocation?, camera: MapCamera, cameraMoves: Channel<MapCamera>) {
    val currentCamera by rememberUpdatedState(camera)
    val currentStart by rememberUpdatedState(start)
    var leashed by remember { mutableStateOf(false) }
    LaunchedEffect(leash) {
        if (leash != null) {
            val point = currentStart ?: DeviceLocation(leash.centerLat, leash.centerLng)
            leashed = true
            cameraMoves.send(MapCamera(point.lat, point.lng, LEASH_ZOOM))
        } else if (leashed) {
            leashed = false
            cameraMoves.send(currentCamera)
        }
    }
}

/** Street level: the 500 m circle fits the screen with room around it. */
private const val LEASH_ZOOM = 15f

/** The only consumer of the VM's events; the exhaustive `when` makes a new event a compile error here. */
@Suppress("LongParameterList") // each event's handler
@Composable
private fun MapEvents(
    events: Flow<MapEvent>,
    cameraMoves: Channel<MapCamera>,
    deleter: OwnFartDeleter,
    soundPlayer: SoundPlayer,
    onOpenLogFart: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val currentDeleter by rememberUpdatedState(deleter)
    val currentSoundPlayer by rememberUpdatedState(soundPlayer)
    val currentOnOpenLogFart by rememberUpdatedState(onOpenLogFart)
    val currentOnOpenProfile by rememberUpdatedState(onOpenProfile)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is MapEvent.MoveCamera -> cameraMoves.send(event.camera)
                MapEvent.OpenLogFart -> currentOnOpenLogFart()
                // Never awaited; a rejection arrives through the shell's snackbar (OwnFartDeleter).
                is MapEvent.DeleteFart -> currentDeleter.delete(event.fartId)
                is MapEvent.PlaySound -> currentSoundPlayer.play(event.soundId)
                MapEvent.OpenProfile -> currentOnOpenProfile()
                MapEvent.OpenSettings -> currentOnOpenSettings()
            }
        }
    }
}

/**
 * What the shell hands the map: a fart Log Fart just logged, a camera "View on Map" asks for, a fart a push or link
 * opens (each taken once), and the map's camera, kept in [lastCamera] for the Social tab (which starts where the map
 * was left).
 */
@Composable
private fun MapHandOffs(
    camera: MapCamera,
    lastCamera: LastMapCamera,
    logged: LoggedFart?,
    onFocusNewFart: (LoggedFart) -> Unit,
    focus: MapCamera?,
    onFocusFart: (MapCamera) -> Unit,
    openFart: FartLink?,
    onOpenFart: (FartLink) -> Unit,
) {
    val currentOnFocusNewFart by rememberUpdatedState(onFocusNewFart)
    val currentOnFocusFart by rememberUpdatedState(onFocusFart)
    val currentOnOpenFart by rememberUpdatedState(onOpenFart)
    // `camera` only changes on a camera idle, so this is the map's last resting place.
    LaunchedEffect(camera) { lastCamera.update(camera) }
    LaunchedEffect(logged) { if (logged != null) currentOnFocusNewFart(logged) }
    LaunchedEffect(focus) { if (focus != null) currentOnFocusFart(focus) }
    LaunchedEffect(openFart) { if (openFart != null) currentOnOpenFart(openFart) }
}

/**
 * A sheet closed or switched any other way (its fart left the map, a filter change, another fart opened) takes the
 * report/block flow with it, so reopening a fart never resurrects an old flow.
 */
@Composable
private fun DropStaleSafetyFlow(openFartId: String?, safetyFartId: String?, onStale: () -> Unit) {
    val currentOnStale by rememberUpdatedState(onStale)
    LaunchedEffect(openFartId, safetyFartId) {
        if (safetyFartId != null && safetyFartId != openFartId) currentOnStale()
    }
}

/**
 * [safety] is the report/block flow (STORY-01-05-03); it is drawn only over the sheet of the fart it was opened on,
 * and closing that sheet closes the flow too. The map runs under the bar's dock strip, so the bottom slot keeps
 * [ComponentSize.fabDockOffset] clear: a card there sits above 💨, never over it.
 */
@Composable
fun MapScreen(
    state: MapState,
    mapHost: MapHost,
    onAction: (MapAction) -> Unit,
    modifier: Modifier = Modifier,
    cameraMoves: Flow<MapCamera> = emptyFlow(),
    safety: FartSafetyState = FartSafetyState(),
    onSafetyAction: (FartSafetyAction) -> Unit = {},
    onOpenStore: (String) -> Unit = {},
    onCameraMove: () -> Unit = {},
    leash: MapLeash? = null,
    onLeashCamera: (lat: Double, lng: Double) -> Unit = { _, _ -> },
    bottomCard: (@Composable (Modifier) -> Unit)? = null,
    onMapTap: () -> Unit = {},
    onOpenAuthor: ((String) -> Unit)? = null,
) {
    // The open fart's sheet sits over the whole screen; at half height the map above it stays live.
    FartSheetHost(
        fart = state.selectedFart,
        uid = state.uid,
        nowEpochMs = state.nowEpochMs,
        safety = safety,
        onSafetyAction = onSafetyAction,
        onRequestDelete = { onAction(MapAction.RequestDeleteFromDetail) },
        onDismiss = { onAction(MapAction.DetailDismissed) },
        onPlaySound = { onAction(MapAction.PlaySoundTapped) },
        modifier = modifier.fillMaxSize(),
        onOpenStore = onOpenStore,
        onExpand = { onAction(MapAction.SheetExpanded) },
        myLocation = state.myLocation,
        bottomInset = ComponentSize.fabDockOffset,
        onOpenAuthor = onOpenAuthor,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // One map either way, so adjust mode never rebuilds the native view.
            mapHost.Content(
                markers = if (leash != null) leashMarkers(leash) else mapMarkers(state),
                initialCamera = state.camera,
                cameraMoves = cameraMoves,
                onMarkerTap = {
                    if (leash == null) {
                        onMapTap()
                        onAction(MapAction.MarkerTapped(it))
                    }
                },
                onMapTap = {
                    if (leash == null) {
                        onMapTap()
                        onAction(MapAction.MapTapped)
                    }
                },
                onCameraMove = { if (leash == null) onCameraMove() },
                onCameraIdle = { viewport, camera ->
                    if (leash != null) {
                        onLeashCamera(camera.lat, camera.lng)
                    } else {
                        onAction(MapAction.CameraIdle(viewport, camera))
                    }
                },
                interactive = true,
                leash = leash,
                modifier = Modifier.fillMaxSize(),
            )
            // Adjust mode: the log sheet draws its own pin, chip and bar over a bare map.
            if (leash == null) MapChrome(state = state, onAction = onAction, bottomCard = bottomCard)
        }
    }
    MapOverlays(state = state, onAction = onAction)
}

/**
 * What sits over the map outside adjust mode: the new fart's marker drop at the centre (the camera rests on it), the
 * HUD at the top, and the locate button and bottom slot (or the shell's [bottomCard]) above 💨.
 */
@Composable
private fun BoxScope.MapChrome(
    state: MapState,
    onAction: (MapAction) -> Unit,
    bottomCard: (@Composable (Modifier) -> Unit)?,
) {
    val drop = state.dropping
    if (drop != null) {
        key(drop.fartId) {
            // Leaving composition before landing (tab switch) still hands the marker back.
            val handBack by rememberUpdatedState(onAction)
            DisposableEffect(Unit) { onDispose { handBack(MapAction.DropLanded) } }
            MarkerDrop(
                glyph = avatarGlyph(drop.avatarId),
                flavorStep = drop.flavorStep,
                pending = drop.pending,
                onLand = { onAction(MapAction.DropLanded) },
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
    MapTop(
        state = state,
        onAction = onAction,
        modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(horizontal = Spacing.md),
    )
    MapBottom(
        state = state,
        onAction = onAction,
        bottomCard = bottomCard,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(bottom = ComponentSize.fabDockOffset + Spacing.md),
    )
}

/** Adjust mode draws only the user's own fix, at the leash's centre. */
@Composable
private fun leashMarkers(leash: MapLeash): List<MapMarker> =
    listOf(
        DeviceLocation(leash.centerLat, leash.centerLng).toMeMarker(stringResource(Res.string.component_you_are_here))
    )

/** Everything the native map draws, in drawing order: region bubbles or farts and clusters, then the user's dot. */
@Composable
private fun mapMarkers(state: MapState): List<MapMarker> {
    val posting = stringResource(Res.string.map_marker_posting)
    val officialTag = stringResource(Res.string.map_official_tag).displayCaps()
    val markers = mutableListOf<MapMarker>()
    state.regions.forEach { region ->
        val description = pluralStringResource(Res.plurals.map_region_description, region.count, region.count)
        markers += region.toMarker(label = compactCount(region.count), description = description)
    }
    state.clustered.clusters.forEach { cluster ->
        val description = pluralStringResource(Res.plurals.component_cluster_description, cluster.count, cluster.count)
        markers += cluster.toMarker(label = compactCount(cluster.count), description = description)
    }
    // The dropping fart is drawn by the drop overlay until it lands.
    state.clustered.singles.filter { it.id != state.dropping?.fartId }.forEach { fart ->
        val label = fart.markerLabel(state.uid, state.nowEpochMs)
        markers += fart.toMarker(
            label = label,
            pendingLabel = if (fart.isPending) withState(label, posting) else label,
            uid = state.uid,
            officialTag = officialTag,
        )
    }
    state.myLocation?.let { markers += it.toMeMarker(stringResource(Res.string.component_you_are_here)) }
    return markers
}

/** The HUD, the My / Global tabs, the loading and offline chips, and the capped card. */
@Composable
private fun MapTop(state: MapState, onAction: (MapAction) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(top = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        MapHudBar(
            avatar = avatarGlyph(state.hud.avatarId),
            streak = state.hud.streak?.takeIf { it > 0 }?.toString(),
            total = state.hud.fartsLogged?.toString() ?: stringResource(Res.string.map_hud_total_unknown),
            onSettings = { onAction(MapAction.SettingsTapped) },
            onAvatar = { onAction(MapAction.AvatarTapped) },
        )
        FilterTabs(selected = state.filter, onSelect = { onAction(MapAction.FilterSelected(it)) })
        StatusChips(state.status, state.showOffline)
        val status = state.status
        if (state.layer == MapLayer.FARTS && status is MapDataStatus.Ready && status.isTruncated) {
            SlotCard(
                emoji = "🔍", // strings-ok: decorative emoji
                title = stringResource(Res.string.map_truncated_title),
                body = stringResource(Res.string.map_truncated_body),
            )
        }
    }
}

/** My / Friends / Global (explore-map decisions 2, 3; follow-graph decision 9). */
private val filterTabs: List<Pair<MapFilter, StringResource>> = listOf(
    MapFilter.MINE to Res.string.map_filter_mine,
    MapFilter.FOLLOWERS to Res.string.map_filter_followers,
    MapFilter.EVERYONE to Res.string.map_filter_everyone,
)

@Composable
private fun FilterTabs(selected: MapFilter, onSelect: (MapFilter) -> Unit) {
    val groupLabel = stringResource(Res.string.map_filter_label)
    SegmentedControl(
        options = filterTabs.map { stringResource(it.second) },
        selectedIndex = filterTabs.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        onSelect = { onSelect(filterTabs[it].first) },
        modifier = Modifier.width(ComponentSize.mapTabsWidth).semantics { contentDescription = groupLabel },
    )
}

@Composable
private fun StatusChips(status: MapDataStatus, showOffline: Boolean) {
    when {
        status == MapDataStatus.Loading -> LoadingChip()
        status is MapDataStatus.Ready && status.isFromCache && showOffline ->
            OfflineBanner(text = stringResource(Res.string.map_offline), modifier = Modifier.width(IntrinsicChipWidth))
    }
}

private val IntrinsicChipWidth = ComponentSize.mapBannerWidth

/** "Sniffing…" while markers load (`mockups/map.html` frame 4). */
@Composable
private fun LoadingChip() {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(Res.string.state_loading)
    Row(
        modifier = Modifier
            .background(colors.surface.copy(alpha = GLASS), PillShape)
            .border(ChipBorder, colors.outlineVariant, PillShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs + Spacing.xxs)
            .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(Spacing.lg - Spacing.xxs), strokeWidth = Spacing.xxs)
        Text(
            text = stringResource(Res.string.map_loading),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
        )
    }
}

private const val GLASS = 0.92f
private val ChipBorder = Spacing.xxs / 2

/**
 * Center on me, then the slot above the bar ([MapSlot]). Center on me rides above whatever the slot shows.
 */
@Composable
private fun MapBottom(
    state: MapState,
    onAction: (MapAction) -> Unit,
    modifier: Modifier = Modifier,
    bottomCard: (@Composable (Modifier) -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        LocateButton(
            isLocating = state.isLocating,
            onClick = { onAction(MapAction.LocateMe) },
            modifier = Modifier.padding(end = Spacing.screenEdge),
        )
        if (bottomCard != null) {
            bottomCard(
                Modifier.padding(horizontal = Spacing.screenEdge)
            )
        } else {
            MapSlot(state, onAction)
        }
    }
}

/** The one thing the slot holds, by priority: a location or open notice, the error, "be the first", the carousel. */
@Composable
private fun MapSlot(state: MapState, onAction: (MapAction) -> Unit) {
    val status = state.status
    val cardModifier = Modifier.padding(horizontal = Spacing.screenEdge)
    val notice = state.locationNotice
    val open = state.openNotice
    when {
        notice != null -> LocationNoticeCard(
            modifier = cardModifier,
            notice = notice,
            onDismiss = { onAction(MapAction.DismissLocationNotice) },
            onOpenSettings = { onAction(MapAction.OpenLocationSettings) },
        )
        open != null -> OpenNoticeCard(
            modifier = cardModifier,
            notice = open,
            onDismiss = { onAction(MapAction.DismissOpenNotice) },
        )
        status is MapDataStatus.Failed -> SlotCard(
            modifier = cardModifier,
            emoji = "🌫️", // strings-ok: decorative emoji
            title = stringResource(Res.string.map_error_title),
            body = stringResource(status.error.messageResource()),
            action = {
                FartButton(
                    text = stringResource(Res.string.state_retry),
                    onClick = { onAction(MapAction.Retry) },
                    variant = ButtonVariant.Tonal,
                    size = ButtonSize.Small,
                )
            },
        )
        state.showNoCrew || state.showCrewElsewhere -> FriendsEmptyCard(state.showNoCrew, onAction, cardModifier)
        state.showBeTheFirst -> SlotCard(
            modifier = cardModifier,
            emoji = "🌬️", // strings-ok: decorative emoji
            title = stringResource(Res.string.map_be_first_title),
            body = stringResource(Res.string.map_be_first_body),
            action = {
                FartButton(
                    text = stringResource(Res.string.map_be_first_action),
                    onClick = { onAction(MapAction.LogFartTapped) },
                    size = ButtonSize.Small,
                )
            },
        )
        state.showCarousel -> NearbyCarousel(
            cards = state.carousel,
            nowEpochMs = state.nowEpochMs,
            myLocation = state.myLocation,
            onCardClick = { onAction(MapAction.CarouselCardTapped(it)) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * The Friends tab's empty cards (`02-follow-graph/screens/map-friends-tab.md`): following nobody ("Find farters" opens
 * Global), or nothing of the crew in view ("Zoom out").
 */
@Composable
private fun FriendsEmptyCard(noCrew: Boolean, onAction: (MapAction) -> Unit, modifier: Modifier = Modifier) {
    val actionText = if (noCrew) Res.string.map_no_crew_action else Res.string.map_crew_elsewhere_action
    SlotCard(
        modifier = modifier,
        emoji = if (noCrew) "🫥" else "🔭", // strings-ok: decorative emoji
        title = stringResource(if (noCrew) Res.string.map_no_crew_title else Res.string.map_crew_elsewhere_title),
        body = stringResource(if (noCrew) Res.string.map_no_crew_body else Res.string.map_crew_elsewhere_body),
        action = {
            FartButton(
                text = stringResource(actionText),
                onClick = { onAction(if (noCrew) MapAction.FindFartersTapped else MapAction.ZoomOutTapped) },
                variant = if (noCrew) ButtonVariant.Primary else ButtonVariant.Tonal,
                size = ButtonSize.Small,
            )
        },
    )
}

/** Center on me (◎, glass): the first tap shows the primer while the OS may still ask; a spinner while locating. */
@Composable
private fun LocateButton(isLocating: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    if (isLocating) {
        val colors = MaterialTheme.colorScheme
        val description = stringResource(Res.string.map_locating)
        Box(
            modifier = modifier
                .size(Spacing.minTouchTarget)
                .background(colors.surface.copy(alpha = GLASS), CircleShape)
                .border(ChipBorder, colors.outlineVariant, CircleShape)
                .clearAndSetSemantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(Spacing.xl), strokeWidth = Spacing.xxs)
        }
    } else {
        FartIconButton(
            icon = "◎", // strings-ok: icon glyph; the label is the content description
            contentDescription = stringResource(Res.string.map_locate_me),
            onClick = onClick,
            modifier = modifier,
            glass = true,
        )
    }
}

private val noticeTexts: Map<LocationNotice, Triple<String, StringResource, StringResource>> = mapOf(
    LocationNotice.DENIED to Triple("🤷", Res.string.map_location_denied_title, Res.string.map_location_denied_body),
    LocationNotice.BLOCKED to Triple("🙈", Res.string.map_location_blocked_title, Res.string.map_location_blocked_body),
    LocationNotice.SERVICES_OFF to Triple("📴", Res.string.map_location_off_title, Res.string.map_location_off_body),
    LocationNotice.UNAVAILABLE to
        Triple("🕵️", Res.string.map_location_unavailable_title, Res.string.map_location_unavailable_body),
)

/** Denied / blocked (with "Open settings") / services off / no fix: dismissible, the map stays usable. */
@Composable
private fun LocationNoticeCard(
    notice: LocationNotice,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (emoji, title, body) = noticeTexts.getValue(notice)
    SlotCard(
        modifier = modifier,
        emoji = emoji,
        title = stringResource(title),
        body = stringResource(body),
        action = {
            Column(horizontalAlignment = Alignment.End) {
                if (notice == LocationNotice.BLOCKED) {
                    FartButton(
                        text = stringResource(Res.string.map_location_open_settings),
                        onClick = onOpenSettings,
                        variant = ButtonVariant.Tonal,
                        size = ButtonSize.Small,
                    )
                }
                FartButton(
                    text = stringResource(Res.string.map_location_dismiss),
                    onClick = onDismiss,
                    variant = ButtonVariant.Text,
                    size = ButtonSize.Small,
                )
            }
        },
    )
}

private val openNoticeTexts: Map<OpenNotice, Pair<StringResource, StringResource>> = mapOf(
    OpenNotice.UNAVAILABLE to (Res.string.map_open_unavailable_title to Res.string.map_open_unavailable_body),
    OpenNotice.FAILED to (Res.string.map_open_failed_title to Res.string.map_open_failed_body),
)

/** A fart opened from a push or link that can't be shown (STORY-01-08-04); dismissible, no retry. */
@Composable
private fun OpenNoticeCard(notice: OpenNotice, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val (title, body) = openNoticeTexts.getValue(notice)
    SlotCard(
        modifier = modifier,
        emoji = "💨", // strings-ok: decorative emoji
        title = stringResource(title),
        body = stringResource(body),
        action = {
            FartButton(
                text = stringResource(Res.string.map_open_dismiss),
                onClick = onDismiss,
                variant = ButtonVariant.Text,
                size = ButtonSize.Small,
            )
        },
    )
}

/** The raised card over the map (`c-card c-card--raised`): emoji, title and body, an optional action on the right. */
@Composable
private fun SlotCard(
    emoji: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    FartCard(modifier = modifier.fillMaxWidth(), raised = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.clearAndSetSemantics {})
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.xxs),
                )
            }
            action?.invoke()
        }
    }
}

/** The open fart's delete dialog and the location primer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MapOverlays(state: MapState, onAction: (MapAction) -> Unit) {
    if (state.pendingDeleteId != null) {
        DeleteFartDialog(
            onConfirm = { onAction(MapAction.ConfirmDelete) },
            onDismiss = { onAction(MapAction.DismissDelete) },
        )
    }
    if (state.showLocationPrimer) {
        FartBottomSheet(onDismiss = { onAction(MapAction.PrimerDismissed) }) {
            LocationPrimerContent(
                onAccept = { onAction(MapAction.PrimerAccepted) },
                onLater = { onAction(MapAction.PrimerDismissed) },
            )
        }
    }
}

/** The primer (`mockups/map.html` frame 6): honest about fuzzing; "Sure" leads to the OS prompt. */
@Composable
private fun LocationPrimerContent(onAccept: () -> Unit, onLater: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.sheetPadding).padding(bottom = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = "📍", // strings-ok: decorative emoji
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            text = stringResource(Res.string.map_primer_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.map_primer_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(bottom = Spacing.md),
        )
        FartButton(
            text = stringResource(Res.string.map_primer_accept),
            onClick = onAccept,
            modifier = Modifier.fillMaxWidth(),
        )
        FartButton(
            text = stringResource(Res.string.map_primer_later),
            onClick = onLater,
            variant = ButtonVariant.Text,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val PREVIEW_NOW = 1_764_000_000_000L

private val previewFarts = listOf(
    MapFart(
        "a",
        "me",
        41.01,
        28.97,
        3,
        PREVIEW_NOW - 2 * 3_600_000,
        VisibilityMode.PUBLIC,
        avatarId = "avatar_free_bean"
    ),
    MapFart("b", "other", 41.02, 28.99, 5, PREVIEW_NOW - 60_000, VisibilityMode.PUBLIC),
    MapFart(
        "official_x", MapFart.OFFICIAL_AUTHOR_UID, 41.008, 28.98, 1, 0, VisibilityMode.PUBLIC,
        description = "Sultan's breeze", isOfficial = true,
    ),
)

private val previewReady = MapState(
    farts = previewFarts,
    clustered = Clustered(
        previewFarts,
        listOf(FartCluster("cluster:12:1:1", 41.03, 29.0, 12, 41.02, 28.99, 41.04, 29.01)),
    ),
    status = MapDataStatus.Ready(false),
    uid = "me",
    nowEpochMs = PREVIEW_NOW,
    hud = MapHud(avatarId = "avatar_free_bean", fartsLogged = 42),
    myLocation = DeviceLocation(41.0, 28.96),
)

@Composable
private fun Preview(state: MapState) = FartMapTheme {
    MapScreen(state = state, mapHost = StaticMapHost, onAction = {})
}

@Preview
@Composable
private fun MapScreenLoadingPreview() = Preview(MapState())

@Preview
@Composable
private fun MapScreenReadyPreview() = Preview(previewReady)

@Preview
@Composable
@Suppress("MagicNumber") // preview sample data
private fun MapScreenRegionsPreview() = Preview(
    MapState(
        layer = MapLayer.FINE_REGIONS,
        regions = listOf(RegionBubble("sxk9", 4, 41.0, 28.9, 312), RegionBubble("sxk3", 4, 40.8, 29.1, 1_200)),
        status = MapDataStatus.Ready(false),
    ),
)

@Preview
@Composable
private fun MapScreenBeTheFirstPreview() = Preview(MapState(status = MapDataStatus.Ready(false)))

@Preview
@Composable
private fun MapScreenFriendsNoCrewPreview() =
    Preview(MapState(filter = MapFilter.FOLLOWERS, followingCount = 0, status = MapDataStatus.Ready(false)))

@Preview
@Composable
private fun MapScreenFriendsElsewherePreview() =
    Preview(MapState(filter = MapFilter.FOLLOWERS, followingCount = 4, status = MapDataStatus.Ready(false)))

@Preview
@Composable
private fun MapScreenCappedPreview() =
    Preview(previewReady.copy(status = MapDataStatus.Ready(isFromCache = false, isTruncated = true)))

@Preview
@Composable
private fun MapScreenErrorPreview() = Preview(MapState(status = MapDataStatus.Failed(AppError.NetworkUnavailable)))

@Preview
@Composable
private fun MapScreenOfflinePreview() =
    Preview(previewReady.copy(status = MapDataStatus.Ready(isFromCache = true), showOffline = true))

@Preview
@Composable
private fun MapScreenLocatingPreview() = Preview(previewReady.copy(isLocating = true))

@Preview
@Composable
private fun MapScreenPrimerPreview() = FartMapTheme { LocationPrimerContent(onAccept = {}, onLater = {}) }

@Preview
@Composable
private fun MapScreenLocationDeniedPreview() = Preview(previewReady.copy(locationNotice = LocationNotice.DENIED))

@Preview
@Composable
private fun MapScreenLocationBlockedPreview() = Preview(previewReady.copy(locationNotice = LocationNotice.BLOCKED))

@Preview
@Composable
private fun MapScreenLocationOffPreview() = Preview(previewReady.copy(locationNotice = LocationNotice.SERVICES_OFF))

@Preview
@Composable
private fun MapScreenLocationUnavailablePreview() =
    Preview(previewReady.copy(locationNotice = LocationNotice.UNAVAILABLE))

@Preview
@Composable
private fun MapScreenOpenUnavailablePreview() = Preview(previewReady.copy(openNotice = OpenNotice.UNAVAILABLE))

@Preview
@Composable
private fun MapScreenOpenFailedPreview() = Preview(previewReady.copy(openNotice = OpenNotice.FAILED))

@Preview
@Composable
private fun MapScreenDeleteDialogPreview() = Preview(previewReady.copy(selectedMarkerId = "a", pendingDeleteId = "a"))
