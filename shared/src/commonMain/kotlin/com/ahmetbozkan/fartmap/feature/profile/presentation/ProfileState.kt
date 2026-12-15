package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionPreview
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * The Profile tab (`16-my-profile/screens/my-profile.md`): identity, streak and stats, the guest link card, the
 * Collection card and "My farts", in one scroll. [canLink] is true only for an Active anonymous session; [linking] is
 * true while a link runs. [canEditAvatar] needs an Active session whose profile doc is there. [avatarOptionsLoaded] is
 * false until the catalog and the owned set have both arrived, so the picker never offers a half-loaded list.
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
    val avatarPickerOpen: Boolean = false,
    val avatarOptionsLoaded: Boolean = false,
    val avatarOptions: List<CosmeticOption> = emptyList(),
) {
    val canEditAvatar: Boolean get() = header.displayName != null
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

    /** The ⚙ in the top bar (STORY-01-07-01). */
    data object OpenSettings : ProfileAction

    data object EditAvatar : ProfileAction

    data object DismissAvatarPicker : ProfileAction

    /** A picker row: usable → worn, current → close, locked → the unlock sheet. */
    data class AvatarTapped(val avatarId: String) : ProfileAction

    /** The unlock sheet saw the server grant [avatarId] (never from the client); it is worn at once. */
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
    data object OpenWardrobe : ProfileEvent

    data object OpenSettings : ProfileEvent

    data class OpenUnlock(val target: UnlockTarget.Item) : ProfileEvent

    data class OpenFart(val fartId: String) : ProfileEvent

    data object OpenLog : ProfileEvent

    data object Linked : ProfileEvent

    /** The Google account already belongs to another Fart Map account; the guest session stays. */
    data object LinkConflict : ProfileEvent

    data class ShowMessage(val error: AppError) : ProfileEvent
}
