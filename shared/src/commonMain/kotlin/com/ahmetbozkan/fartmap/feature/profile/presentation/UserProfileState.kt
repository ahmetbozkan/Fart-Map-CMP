package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError

/** What the page as a whole shows (`18-other-profiles/screens/someone-profile.md`, states table). */
enum class UserProfilePage {
    /** Nothing heard yet: placeholder blocks. */
    LOADING,

    /** The profile: identity, counts, button, stats and their farts. */
    READY,

    /** The viewer blocked them: the blocked card with Unblock (decision 9). */
    BLOCKED,

    /** No public profile (deleted or never made): "This farter has left the building" (decision 10). */
    NOT_AVAILABLE,

    /** No answer at all (offline with nothing cached, or too slow): a line and Retry. */
    FAILED,
}

/** The Follow button (decision 2). [HIDDEN]: the gate says NONE or couldn't be read (fail closed, decision 4). */
enum class FollowButton { HIDDEN, FOLLOW, REQUEST, REQUESTED, FOLLOWING }

/** The confirm sheet behind a tap on Following or Requested (decision 3). */
enum class FollowConfirm { UNFOLLOW, CANCEL_REQUEST }

/**
 * Someone's profile. [header] reuses My profile's identity state; [streakSeed] keeps the calm streak line stable for
 * this person. [farts] is "Their farts"; [nothingPublic] replaces it when the gate is NONE or the list was refused.
 * [safety] / [reportReason] drive the report sheet and the block and unblock dialogs, [look] the "Get this look" sheet.
 */
data class UserProfileState(
    val page: UserProfilePage = UserProfilePage.LOADING,
    val header: ProfileHeaderState = ProfileHeaderState(),
    val counts: FollowCounts? = null,
    /** Their Following count opens their list: they opted in and the rules would let the viewer read it (decision 5). */
    val followingOpen: Boolean = false,
    val button: FollowButton = FollowButton.HIDDEN,
    val followBusy: Boolean = false,
    val confirm: FollowConfirm? = null,
    val stats: ProfileStats? = null,
    val statsFailed: Boolean = false,
    val farts: HistoryState = HistoryState(),
    val nothingPublic: Boolean = false,
    val offline: Boolean = false,
    val safety: UserSafetyStep = UserSafetyStep.NONE,
    val reportReason: ReportReason? = null,
    val look: LookSheet? = null,
    val streakSeed: Int = 0,
) {
    /** "Also block them" on the report thank-you: not for someone already blocked. */
    val canBlockAfterReport: Boolean get() = safety == UserSafetyStep.REPORT_SENT && page != UserProfilePage.BLOCKED
}

/** Where the report/block flow on this profile is (decision 8). */
enum class UserSafetyStep { NONE, REPORT_PICK, REPORT_SENT, BLOCK_CONFIRM, UNBLOCK_CONFIRM }

/**
 * "Get this look" (decision 11): their avatar and how the viewer gets it. [status] is the viewer's: OWNED or FREE →
 * "Wear it"; LOCKED → "See in Store". [wearing]: the viewer already wears it (no button).
 */
data class LookSheet(
    val avatarId: String,
    val name: String?,
    val status: CosmeticStatus,
    val wearing: Boolean = false,
)

sealed interface UserProfileAction {
    data object Back : UserProfileAction

    data object OpenFollowing : UserProfileAction

    /** Retry on the failed page: the profile, the gate and whatever else failed. */
    data object Retry : UserProfileAction

    /** The page is shown again (back from the Map): the first farts page and the stats reload if they failed. */
    data object Refresh : UserProfileAction

    data object FollowTapped : UserProfileAction

    /** The confirm sheet's Unfollow / Cancel request. */
    data object ConfirmFollowChange : UserProfileAction

    data object DismissConfirm : UserProfileAction

    data object RetryStats : UserProfileAction

    data object LoadMore : UserProfileAction

    data object RetryPage : UserProfileAction

    data object RetryFarts : UserProfileAction

    data class FartTapped(val fartId: String) : UserProfileAction

    data object OpenReport : UserProfileAction

    data class PickReason(val reason: ReportReason) : UserProfileAction

    data object SubmitReport : UserProfileAction

    data object OpenBlock : UserProfileAction

    /** "Also block them" on the report thank-you. */
    data object BlockAfterReport : UserProfileAction

    data object ConfirmBlock : UserProfileAction

    data object DismissSafety : UserProfileAction

    /** Unblock on the blocked card: asks first (blocked-people decision 2). */
    data object OpenUnblock : UserProfileAction

    data object ConfirmUnblock : UserProfileAction

    /** Their avatar: the "Get this look" sheet. */
    data object AvatarTapped : UserProfileAction

    data object WearLook : UserProfileAction

    data object LookInStore : UserProfileAction

    data object DismissLook : UserProfileAction
}

sealed interface UserProfileEvent {
    data object Close : UserProfileEvent

    data object OpenFollowing : UserProfileEvent

    /** A row of "Their farts": the Map tab opens its sheet; Back returns here (journey decision 4). */
    data class OpenFart(val fartId: String) : UserProfileEvent

    /** "See in Store" on the look sheet: opens the Store at that avatar. */
    data class OpenStore(val avatarId: String) : UserProfileEvent

    /** A follow change failed; [canRetry] is false offline (following needs a connection). */
    data class FollowFailed(val error: AppError, val canRetry: Boolean) : UserProfileEvent

    /** "Wear it" went out: their look is the viewer's now. */
    data object LookWorn : UserProfileEvent

    data object Unblocked : UserProfileEvent

    data class ShowMessage(val error: AppError) : UserProfileEvent
}

/** One row of "Their farts" carries a "Friends" tag when it is a followers-only fart (decision 7). */
internal val MapFart.isFriendsOnly: Boolean
    get() = visibility == VisibilityMode.FOLLOWERS
