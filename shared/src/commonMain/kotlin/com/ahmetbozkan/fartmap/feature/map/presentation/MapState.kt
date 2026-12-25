package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.map.MapLayer
import com.ahmetbozkan.fartmap.core.domain.map.RegionBubble
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.map.domain.Clustered

/**
 * The Map tab (MAP-01..03). [farts] are the loaded farts inside [viewport] for [filter]; [status] says whether that
 * data is loading, ready (possibly from the offline cache) or failed. [camera] follows the user's gestures, so a
 * recreated map (after a tab switch) opens where it was left. [selectedMarkerId] is what the detail sheet (EPIC-01-05)
 * opens. [uid] marks the user's own farts; [nowEpochMs] anchors "2 hours ago" in marker labels. [isLocating] is true
 * while "center on me" looks up the device location; [locationNotice] explains why it couldn't (STORY-01-03-04).
 * [pendingDeleteId] is the own fart whose delete confirmation is open (STORY-01-04-05).
 *
 * Explore-map chunk 4 (`screens/map.md`): [layer] says whether the map shows farts or regional counts at this zoom;
 * [clustered] is [farts] folded into clusters for drawing; [regions] are the count bubbles of a region layer.
 * [myLocation] is the user's own last fix (the you-are-here dot; never anyone else's point, never logged).
 * [showLocationPrimer] is the sheet before the OS prompt; [hud] feeds the HUD bar.
 */
data class MapState(
    val camera: MapCamera = DEFAULT_CAMERA,
    val viewport: MapViewport? = null,
    val selectedMarkerId: String? = null,
    /**
     * The open fart's snapshot for the detail sheet, taken from the loaded list so panning the map away doesn't
     * close the sheet. Always matches [selectedMarkerId] (STORY-01-05-01).
     */
    val selectedFart: MapFart? = null,
    val filter: MapFilter = MapFilter.DEFAULT,
    val farts: List<MapFart> = emptyList(),
    val status: MapDataStatus = MapDataStatus.Loading,
    val uid: String? = null,
    val nowEpochMs: Long = 0L,
    val isLocating: Boolean = false,
    val locationNotice: LocationNotice? = null,
    val pendingDeleteId: String? = null,
    /** Why a fart opened from a push or link couldn't be shown (STORY-01-08-04); a dismissible card. */
    val openNotice: OpenNotice? = null,
    /**
     * The offline chip. Each pan opens new listeners whose first answer comes from the cache, so a cached answer
     * shows the chip only after it has lasted [MapViewModel]'s grace period without a server answer.
     */
    val showOffline: Boolean = false,
    val layer: MapLayer = MapLayer.FARTS,
    val clustered: Clustered = Clustered.EMPTY,
    val regions: List<RegionBubble> = emptyList(),
    val myLocation: DeviceLocation? = null,
    val showLocationPrimer: Boolean = false,
    val hud: MapHud = MapHud(),
    /** How many people the user follows (server-kept); null until it loads. Drives the Friends tab's empty cards. */
    val followingCount: Int? = null,
    /** The just-logged fart while its marker drops in (logged-confirmation decision 1); left out of the markers. */
    val dropping: DroppingFart? = null,
    /** A fart from a push, link or another tab is being looked up; its sheet or notice comes next. */
    val isOpeningFart: Boolean = false,
) {
    /** Nothing is open on the map or about to be: the only moment the starter pack offer may show (`starter-pack.md`). */
    val isCalm: Boolean
        get() = selectedMarkerId == null && selectedFart == null && pendingDeleteId == null && !showLocationPrimer &&
            openNotice == null && locationNotice == null && dropping == null && !isOpeningFart && !isLocating

    /**
     * The "be the first" card (`screens/map.md` empty view): zoomed in, the data loaded and complete, nothing in view
     * under the active tab, and no other card in the slot above the bar.
     */
    val showBeTheFirst: Boolean
        get() = filter != MapFilter.FOLLOWERS && nothingInView

    /**
     * The Friends tab's "no crew yet" card (`02-follow-graph/screens/map-friends-tab.md`): the user follows nobody, at
     * any zoom. "Find farters" switches to Global.
     */
    val showNoCrew: Boolean
        get() = filter == MapFilter.FOLLOWERS && followingCount == 0 && status is MapDataStatus.Ready &&
            farts.isEmpty() && locationNotice == null && openNotice == null

    /**
     * The Friends tab with people followed but none of their farts in view: "Zoom out". Not when the map can't zoom
     * out any further (the button would do nothing).
     */
    val showCrewElsewhere: Boolean
        get() = filter == MapFilter.FOLLOWERS && (followingCount ?: 0) > 0 && nothingInView &&
            camera.zoom > MapCamera.MIN_ZOOM

    /** Zoomed in, the data loaded and complete, nothing in view, and no notice in the slot. */
    private val nothingInView: Boolean
        get() = layer == MapLayer.FARTS &&
            status is MapDataStatus.Ready && !status.isTruncated &&
            farts.isEmpty() && locationNotice == null && openNotice == null

    /**
     * The nearby carousel (journey decision 7, `screens/nearby-carousel.md`): the newest farts in view, clustered ones
     * included, at most [CAROUSEL_SIZE]. Empty in a region layer, which loads no farts.
     */
    val carousel: List<MapFart>
        get() = if (layer != MapLayer.FARTS) {
            emptyList()
        } else {
            farts.sortedWith(compareByDescending<MapFart> { it.timestampEpochMs }.thenBy { it.id }).take(CAROUSEL_SIZE)
        }

    /**
     * The carousel shows when it has cards, no sheet is open, the data isn't reloading (a filter or account switch, a
     * layer change, a retry; a pan keeps Ready), and no notice or error holds the slot (one thing in the slot at a
     * time; the carousel comes back when it clears).
     */
    val showCarousel: Boolean
        get() = selectedMarkerId == null && locationNotice == null && openNotice == null &&
            status is MapDataStatus.Ready && carousel.isNotEmpty()

    companion object {
        /** At most this many carousel cards, newest first; no "more" card (owner, 2026-12-12). */
        const val CAROUSEL_SIZE = 20

        /** The start camera until the user taps "center on me" (no prompt at launch, owner, issue #25). */
        val DEFAULT_CAMERA = MapCamera.DEFAULT

        /** Street level, for "center on me". */
        const val CENTER_ZOOM = MapCamera.STREET_ZOOM
    }
}

/**
 * The HUD's numbers (`MapHudBar`): the user's avatar cosmetic id (null until the profile loads), their farts-logged
 * total and their streak as shown today (`UserStats.displayStreak`), both from `user_stats` (null until it loads;
 * the server keeps them, never the client). A streak of 0 hides the 🔥 (my-profile screen decision 12).
 */
data class MapHud(val avatarId: String? = null, val fartsLogged: Int? = null, val streak: Int? = null)

/** Why "center on me" couldn't center; shown as a dismissible card, the map stays fully usable. */
enum class LocationNotice {
    /** Refused; tapping again may ask again (Android). */
    DENIED,

    /** Only the system settings can grant it; the card offers "Open settings". */
    BLOCKED,

    /** Location services are off for the whole device. */
    SERVICES_OFF,

    /** No fix in time. */
    UNAVAILABLE,
}

/** Why a fart opened from a push or a link isn't shown (STORY-01-08-04). No retry: the link can be opened again. */
enum class OpenNotice {
    /** Gone, removed, hidden, not visible to this user, or by a blocked author: one message for all of them. */
    UNAVAILABLE,

    /** The read failed or timed out. */
    FAILED,
}

/** The marker layer's data state (`MapScreen.md` UI states); the base map is always visible. */
sealed interface MapDataStatus {
    data object Loading : MapDataStatus

    /**
     * [isFromCache]: served by the offline cache, shown with the offline chip (LocalData.md §4). [isTruncated]: a
     * listener hit its document limit, so an empty view means "zoom in", not "nothing here".
     */
    data class Ready(val isFromCache: Boolean, val isTruncated: Boolean = false) : MapDataStatus

    data class Failed(val error: AppError) : MapDataStatus
}

/** The marker drop overlay's content: the user's own new fart, drawn at the map's centre (the camera is on it). */
data class DroppingFart(val fartId: String, val avatarId: String, val flavorStep: Int, val pending: Boolean)

sealed interface MapAction {
    /** The Map tab entered composition (tab shown); drives `map_viewed`. */
    data object Shown : MapAction

    data class CameraIdle(val viewport: MapViewport, val camera: MapCamera) : MapAction

    data class MarkerTapped(val markerId: String) : MapAction

    /** A nearby carousel card: flies to the fart at street zoom and opens it (`screens/nearby-carousel.md`). */
    data class CarouselCardTapped(val fartId: String) : MapAction

    data class FilterSelected(val filter: MapFilter) : MapAction

    data object Retry : MapAction

    /** The center-on-me button, its primer and the location notice. */
    sealed interface LocationAction : MapAction

    /** The "center on me" button. */
    data object LocateMe : LocationAction

    /** "Sure, locate me" on the location primer: the OS prompt follows. */
    data object PrimerAccepted : LocationAction

    /** "Not now" (or a dismiss) on the primer: nothing is asked; the next tap shows it again. */
    data object PrimerDismissed : LocationAction

    /** A HUD button. */
    sealed interface HudAction : MapAction

    /** The HUD avatar: opens the Profile tab. */
    data object AvatarTapped : HudAction

    /** The HUD settings button. */
    data object SettingsTapped : HudAction

    data object DismissLocationNotice : LocationAction

    data object OpenLocationSettings : LocationAction

    /** An action from the open fart's detail sheet or its delete dialog. */
    sealed interface SheetAction : MapAction

    /** The detail sheet was closed (drag down or back); clears the selection only. */
    data object DetailDismissed : SheetAction

    /** A tap on the map itself, not on a marker: closes the open fart's sheet; nothing open, nothing happens. */
    data object MapTapped : SheetAction

    /** "Hear it rip" in the detail sheet: plays the open fart's sound, even with "Play sounds on tap" off. */
    data object PlaySoundTapped : SheetAction

    /** The open fart's sheet reached full height (the fart detail): drives `fart_expanded`. */
    data object SheetExpanded : SheetAction

    /** "Delete" in the detail sheet of the user's own fart: opens the confirmation (STORY-01-05-01). */
    data object RequestDeleteFromDetail : SheetAction

    /** "Delete" confirmed in the own-marker dialog (STORY-01-04-05). */
    data object ConfirmDelete : SheetAction

    data object DismissDelete : SheetAction

    /** "Be the first" on the empty card: opens Log a fart at the current camera. */
    data object LogFartTapped : MapAction

    /** What the shell hands the map: a logged fart (and its marker drop) or a "View on Map" camera. */
    sealed interface HandOffAction : MapAction

    /** Log Fart just handed [logged] off: show where its marker lands (STORY-01-04-02). */
    data class FocusLogged(val logged: LoggedFart) : HandOffAction

    /** The drop animation landed (or was skipped): the real marker takes over (logged-confirmation decision 1). */
    data object DropLanded : HandOffAction

    /** "View on Map" from the Social tab, handed through the shell: center on [camera] (STORY-01-07-07). */
    data class FocusFart(val camera: MapCamera) : HandOffAction

    /** Opening a fart from a push or a `fartmap://` link, and its notice (STORY-01-08-04). */
    sealed interface OpenAction : MapAction

    /** A push or link handed through the shell: center on the fart and open its sheet, or show [MapState.openNotice]. */
    data class OpenFart(val link: FartLink) : OpenAction

    /** "Got it" on the open notice. */
    data object DismissOpenNotice : OpenAction

    /** A button on one of the Friends tab's empty cards (`02-follow-graph/screens/map-friends-tab.md`). */
    sealed interface FriendsAction : MapAction

    /** "Find farters": switches to Global, saved like a tab tap. */
    data object FindFartersTapped : FriendsAction

    /** "Zoom out": pulls the camera back a few levels around its centre. */
    data object ZoomOutTapped : FriendsAction
}

/** One-time effects. `MapRoute` is the events' only consumer and maps them exhaustively. */
sealed interface MapEvent {
    /** Animate the map to [camera] (the user's location). The host reports the result through `CameraIdle`. */
    data class MoveCamera(val camera: MapCamera) : MapEvent

    /** Open the log sheet from the "be the first" card (`log_started` entry `map_empty`). */
    data object OpenLogFart : MapEvent

    /** Delete the user's own fart [fartId] (confirmed in the dialog); the route calls `OwnFartDeleter`. */
    data class DeleteFart(val fartId: String) : MapEvent

    /** Play the bundled sound [soundId] (STORY-01-05-04); the route hands it to `SoundPlayer`. */
    data class PlaySound(val soundId: String) : MapEvent

    /** Switch to the Profile tab (the shell owns tab switching). */
    data object OpenProfile : MapEvent

    /** Push Settings. */
    data object OpenSettings : MapEvent
}
