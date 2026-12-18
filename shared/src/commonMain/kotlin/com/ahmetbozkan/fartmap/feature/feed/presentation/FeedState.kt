package com.ahmetbozkan.fartmap.feature.feed.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.presentation.fart.AuthorName
import com.ahmetbozkan.fartmap.core.presentation.fart.DistanceBucket

/** Which body a list shows (`screens/feed.md` states). */
enum class FeedPhase { LOADING, CONTENT, EMPTY, ERROR }

/**
 * One row. [countsKnown] false: a Following row whose live fart couldn't be read, so it shows no count. [distance]:
 * from the device fix, null without one (never from the map camera) and for the user's own farts.
 */
data class FeedRow(val fart: MapFart, val countsKnown: Boolean = true, val distance: DistanceBucket? = null)

/**
 * One segment's list. [next] is the cursor of the next page (null at the end). [pageFailed]: the last next-page read
 * failed and the footer offers a retry. [error] is set in ERROR only (the first page failed with nothing to show).
 * [loadedAtEpochMs] drives the 5-minute refresh on return.
 */
data class FeedList(
    val phase: FeedPhase = FeedPhase.LOADING,
    val rows: List<FeedRow> = emptyList(),
    val next: OwnFartsCursor? = null,
    val isLoadingMore: Boolean = false,
    val pageFailed: Boolean = false,
    val isRefreshing: Boolean = false,
    val error: AppError? = null,
    val loadedAtEpochMs: Long? = null,
)

/** Where Nearby is centred: the device fix, or the map's last camera (then the location chip shows). */
enum class NearbyCentre { DEVICE, MAP_CAMERA }

/**
 * The Feed tab (`15-feed/screens/feed.md`). [segment] is null until the first-open default is known. [names] holds
 * author names by uid (absent = still loading). [blocked] authors are hidden from every list as they change.
 * [selectedFart] is the open sheet, [pendingDeleteId] the own fart whose delete confirmation is open.
 */
data class FeedState(
    val segment: FeedSegment? = null,
    val nearby: FeedList = FeedList(),
    val following: FeedList = FeedList(),
    val reachKm: Int = 1,
    val widened: Boolean = false,
    val centre: NearbyCentre = NearbyCentre.DEVICE,
    val followsAnyone: Boolean = false,
    val isOffline: Boolean = false,
    val uid: String? = null,
    val names: Map<String, AuthorName> = emptyMap(),
    val blocked: Set<String> = emptySet(),
    val nowEpochMs: Long = 0L,
    val selectedFart: MapFart? = null,
    val pendingDeleteId: String? = null,
) {
    fun list(segment: FeedSegment): FeedList = when (segment) {
        FeedSegment.NEARBY -> nearby
        FeedSegment.FOLLOWING -> following
    }

    /** [list]'s rows minus blocked authors; the user's own farts always stay. */
    fun visibleRows(segment: FeedSegment): List<FeedRow> =
        list(segment).rows.filter { it.fart.authorUid == uid || it.fart.authorUid !in blocked }

    companion object {
        const val PAGE_SIZE = 20

        /** Coming back to the tab after this long refreshes the shown list (screen decision 7). */
        const val STALE_AFTER_MS = 5 * 60 * 1_000L
    }
}

sealed interface FeedAction {
    data class SegmentSelected(val segment: FeedSegment) : FeedAction

    /** The tab came into view: refreshes the shown list when it is older than [FeedState.STALE_AFTER_MS]. */
    data object Shown : FeedAction

    /** Pull to refresh on the shown list. */
    data object Refresh : FeedAction

    /** Retry after a first-page error on the shown list. */
    data object Retry : FeedAction

    /** The end of the list came into view, or the page-error footer's retry. */
    data object LoadMore : FeedAction

    data class RowTapped(val fartId: String) : FeedAction

    /** An action that leaves the Feed for another tab or screen (handled by the shell through [FeedEvent]). */
    sealed interface Exit : FeedAction

    data class ViewOnMap(val fartId: String) : Exit

    /** An author on a row or on the sheet opened from the Feed. */
    data class AuthorTapped(val uid: String) : Exit

    /** The "Use my location" chip: asks for location now, and only now. */
    data object UseMyLocation : FeedAction

    /** Empty-state actions. */
    data object LogFirstTapped : Exit

    data object OpenMapTapped : Exit

    data object FindPeopleTapped : Exit

    /** An action from the open fart's sheet or its delete dialog. */
    sealed interface SheetAction : FeedAction

    data object DetailDismissed : SheetAction

    data object PlaySoundTapped : SheetAction

    data object SheetExpanded : SheetAction

    data object RequestDeleteFromDetail : SheetAction

    data object ConfirmDelete : SheetAction

    data object DismissDelete : SheetAction
}

/** One-time effects; `FeedRoute` is the only consumer and maps them exhaustively. */
sealed interface FeedEvent {
    /** Map tab with this fart's sheet open (origin Feed); Back on the Map returns here. */
    data class OpenOnMap(val link: FartLink) : FeedEvent

    data class OpenUser(val uid: String) : FeedEvent

    data object OpenLog : FeedEvent

    data object OpenMap : FeedEvent

    /** Map tab on the Everyone filter. */
    data object FindPeople : FeedEvent

    data class DeleteFart(val fartId: String) : FeedEvent

    data class PlaySound(val soundId: String) : FeedEvent
}
