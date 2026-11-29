package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * The Profile tab (STORY-01-07-05): the header, Edit avatar, the account-link card for guests (ADR-0018 §3), the
 * Wardrobe entry and the Settings entry. [canLink] is true only for an Active anonymous session; [linking] is true
 * while a link runs, and the link action is ignored meanwhile. [canEditAvatar] needs an Active session whose profile
 * doc is there (an update on a missing doc would fail). [avatarOptionsLoaded] is false until the catalog and the owned
 * set have both arrived, so the picker never offers a half-loaded list.
 */
data class ProfileState(
    val canLink: Boolean = false,
    val linking: Boolean = false,
    val header: ProfileHeaderState = ProfileHeaderState(),
    val avatarPickerOpen: Boolean = false,
    val avatarOptionsLoaded: Boolean = false,
    val avatarOptions: List<CosmeticOption> = emptyList(),
) {
    val canEditAvatar: Boolean get() = header.displayName != null
}

/**
 * [loaded] is true once the profile listener has spoken; then a null [displayName] means there is no profile doc yet.
 * [avatarName] is the catalog (or bundled starter) name of [avatarId], null when unknown. [fartCount] is null until
 * the stats arrive; after a stats failure it is null and [fartCountFailed] is true (the Rank tab owns the Retry).
 */
data class ProfileHeaderState(
    val loaded: Boolean = false,
    val displayName: String? = null,
    val avatarId: String? = null,
    val avatarName: String? = null,
    val fartCount: Int? = null,
    val fartCountFailed: Boolean = false,
)

sealed interface ProfileAction {
    data object LinkGoogle : ProfileAction

    /** The Wardrobe card (MON-01), shown to every signed-in user. */
    data object OpenWardrobe : ProfileAction

    /** The Settings card (STORY-01-07-01), shown to every signed-in user. */
    data object OpenSettings : ProfileAction

    data object EditAvatar : ProfileAction

    data object DismissAvatarPicker : ProfileAction

    /** A picker row: usable → worn, current → close, locked → the unlock sheet. */
    data class AvatarTapped(val avatarId: String) : ProfileAction

    /** The unlock sheet saw the server grant [avatarId] (never from the client); it is worn at once. */
    data class AvatarUnlocked(val avatarId: String) : ProfileAction
}

sealed interface ProfileEvent {
    data object OpenWardrobe : ProfileEvent

    data object OpenSettings : ProfileEvent

    data class OpenUnlock(val target: UnlockTarget.Item) : ProfileEvent

    data object Linked : ProfileEvent

    /** The Google account already belongs to another Fart Map account; the guest session stays. */
    data object LinkConflict : ProfileEvent

    data class ShowMessage(val error: AppError) : ProfileEvent
}
