package com.ahmetbozkan.fartmap.feature.social.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.observability.AppError

/** Which body the Social tab shows (`SocialTabScreen.md` UI states). */
enum class SocialPhase { LOADING, CONTENT, EMPTY, ERROR }

/**
 * The Social tab (SOCIAL-01): nearby public [farts], newest first. [hasMore] says another page can be loaded and
 * [isLoadingMore] that it is on its way. [isFromCache] is the offline note flag. [uid] marks the user's own farts;
 * [nowEpochMs] anchors "2 hours ago". [selectedFart] is the open detail sheet and [pendingDeleteId] the own fart whose
 * delete confirmation is open.
 */
data class SocialState(
    val phase: SocialPhase = SocialPhase.LOADING,
    val farts: List<MapFart> = emptyList(),
    val hasMore: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isRefreshing: Boolean = false,
    /** Served by the offline cache: CONTENT and EMPTY show the sync-later note. */
    val isFromCache: Boolean = false,
    /** Set in ERROR only. */
    val error: AppError? = null,
    val uid: String? = null,
    val nowEpochMs: Long = 0L,
    val selectedFart: MapFart? = null,
    val pendingDeleteId: String? = null,
) {
    companion object {
        const val PAGE_SIZE = 20
        const val MAX_LIMIT = 100
    }
}

sealed interface SocialAction {
    /** Retry after an error: subscribes again with the same area and limit. */
    data object Retry : SocialAction

    /** Pull to refresh: resolves the center again and goes back to the first page. */
    data object Refresh : SocialAction

    /** The "load more" footer: grows the limit by one page. */
    data object LoadMore : SocialAction

    /** The empty state's Log CTA. */
    data object LogFartTapped : SocialAction

    /** A card was tapped: opens its detail sheet. */
    data class CardTapped(val fartId: String) : SocialAction

    /** "View on Map" on a card. */
    data class ViewOnMap(val fartId: String) : SocialAction

    /** An action from the open fart's detail sheet or its delete dialog. */
    sealed interface SheetAction : SocialAction

    /** The detail sheet was closed. */
    data object DetailDismissed : SheetAction

    /** "Hear it rip" in the detail sheet. */
    data object PlaySoundTapped : SheetAction

    /** The open fart's sheet reached full height (the fart detail): drives `fart_expanded`. */
    data object SheetExpanded : SheetAction

    /** "Delete" in the sheet of the user's own fart: opens the confirmation. */
    data object RequestDeleteFromDetail : SheetAction

    data object ConfirmDelete : SheetAction

    data object DismissDelete : SheetAction
}

/** One-time effects. `SocialRoute` is the only consumer and maps them exhaustively. */
sealed interface SocialEvent {
    /** Switch to the Map tab centered on [camera] ("View on Map"). */
    data class OpenOnMap(val camera: MapCamera) : SocialEvent

    /** Open Log Fart over the Map tab; [camera] is where its pin picker starts without a device fix. */
    data class OpenLogFart(val camera: MapCamera) : SocialEvent

    /** Delete the user's own fart [fartId] (confirmed in the dialog). */
    data class DeleteFart(val fartId: String) : SocialEvent

    /** Play the bundled sound [soundId]. */
    data class PlaySound(val soundId: String) : SocialEvent
}
