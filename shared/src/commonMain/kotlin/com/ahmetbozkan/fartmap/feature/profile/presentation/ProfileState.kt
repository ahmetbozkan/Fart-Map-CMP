package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionPreview
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * The Profile tab (`16-my-profile/screens/my-profile.md`): identity, streak and stats, the guest link card, the
 * Collection card and "My farts", in one scroll. [canLink] is true only for an Active anonymous session; [linking] is
 * true while a link runs. [canEdit] needs an Active session whose profile doc is there. [nameResetNotice]: the server
 * swapped a banned name for a generated one (edit-profile decision 7); shown once.
 * [stats] is null until the server-kept stats arrive (or after [statsFailed]); [collection] is null until the catalog
 * and the owned set arrive. [offline]: the history came from the local cache with no network.
 */
data class ProfileState(
    val canLink: Boolean = false,
    val linking: Boolean = false,
    val header: ProfileHeaderState = ProfileHeaderState(),
    val stats: ProfileStats? = null,
    val statsFailed: Boolean = false,
    val collection: CollectionPreview? = null,
    val history: HistoryState = HistoryState(),
    val offline: Boolean = false,
    val countrySheetOpen: Boolean = false,
    val nameResetNotice: Boolean = false,
    /** Followers · Following under the name (other-profiles decision 8); null until the counts arrive. */
    val counts: FollowCounts? = null,
) {
    val canEdit: Boolean get() = header.displayName != null
}

/**
 * [loaded] is true once the profile listener has spoken; then a null [displayName] means there is no profile doc yet.
 * [avatarName] is the catalog (or bundled starter) name of [avatarId], null when unknown.
 */
data class ProfileHeaderState(
    val loaded: Boolean = false,
    val displayName: String? = null,
    val avatarId: String? = null,
    val avatarName: String? = null,
    /** The server-written supporter flag: the badge under the name (`20-store/screens/starter-pack.md` decision 4). */
    val isSupporter: Boolean = false,
)

/**
 * The server-kept numbers, ready to show. [streak] is already the display value (0 once a day was missed, decision 5);
 * [countries] are ISO codes in the order marked.
 */
data class ProfileStats(
    val streak: Int,
    val best: Int,
    val hint: StreakHint,
    val farts: Int,
    val reactions: Int,
    val countryCount: Int,
    val countries: List<String>,
)

/** The calm line under the streak (decision 4): never a countdown or a warning. */
enum class StreakHint {
    /** No log has counted yet: "log one to start". */
    NEW,

    /** Alive, last log yesterday, nothing today yet: "today's still open". */
    TODAY_OPEN,

    /** A day was missed and there is a best to beat: the cheeky restart line. */
    LAPSED,

    /** Logged today: no line. */
    NONE,

    /** Someone else's profile with no streak ever: a calm line, no "log one" nudge (other-profiles decision 6). */
    OTHER_NEW,

    /** Someone else's lapsed streak: a calm line, no loss framing (other-profiles decision 6). */
    OTHER_LAPSED,
}

/**
 * "My farts": [rows] newest first (the live first page, then older pages loaded so far). [loading] until the first page
 * arrives; [firstFailed] when it couldn't load; [pageLoading] / [pageFailed] for the next page; [endReached] once
 * there is nothing older.
 */
data class HistoryState(
    val rows: List<MapFart> = emptyList(),
    val loading: Boolean = true,
    val firstFailed: Boolean = false,
    val pageLoading: Boolean = false,
    val pageFailed: Boolean = false,
    val endReached: Boolean = false,
    /** "Now" for the rows' ages, taken when the rows were last published. */
    val nowEpochMs: Long = 0,
)

sealed interface ProfileAction {
    data object LinkGoogle : ProfileAction

    /** The own supporter badge: the all-access status page. */
    data object OpenAllAccess : ProfileAction

    /** The ⚙ in the top bar (STORY-01-07-01). */
    data object OpenSettings : ProfileAction

    /** A count under the name: my lists on that tab (other-profiles decision 8). */
    data class OpenLists(val tab: FollowTab) : ProfileAction

    /** "Edit profile": the edit sheet opens (edit-profile decision 1). */
    data object EditProfile : ProfileAction

    /** "Got it" on the name-reset notice. */
    data object DismissNameNotice : ProfileAction

    /** The unlock sheet (from a locked Collection tile) saw the server grant [avatarId]; it is worn at once. */
    data class AvatarUnlocked(val avatarId: String) : ProfileAction

    data object RetryStats : ProfileAction

    /** The list neared its end: load the next older page. */
    data object LoadMore : ProfileAction

    data object RetryPage : ProfileAction

    data object RetryHistory : ProfileAction

    /** The tab was shown again: older pages reload from the top (decision 8). */
    data object Refresh : ProfileAction

    /** A row of "My farts": the Map tab opens its sheet (journey decision 1). */
    data class FartTapped(val fartId: String) : ProfileAction

    data object OpenCountries : ProfileAction

    data object DismissCountries : ProfileAction

    /** "Store ›" or Browse on the Collection card. */
    data object CollectionStore : ProfileAction

    /** A locked tile on the Collection card: the unlock sheet. */
    data class CollectionLocked(val avatarId: String) : ProfileAction

    /** The Collection card is on screen (sent once per visit by the screen). */
    data object CollectionShown : ProfileAction

    /** "Log your first" on the empty history. */
    data object LogFirst : ProfileAction
}

sealed interface ProfileEvent {
    data object OpenStore : ProfileEvent

    data object OpenSettings : ProfileEvent

    data object OpenAllAccess : ProfileEvent

    data class OpenLists(val tab: FollowTab) : ProfileEvent

    data class OpenUnlock(val target: UnlockTarget.Item) : ProfileEvent

    data object OpenEditProfile : ProfileEvent

    data class OpenFart(val fartId: String) : ProfileEvent

    data object OpenLog : ProfileEvent

    data object Linked : ProfileEvent

    /** The Google account already belongs to another Fart Map account; the guest session stays. */
    data object LinkConflict : ProfileEvent

    data class ShowMessage(val error: AppError) : ProfileEvent
}
