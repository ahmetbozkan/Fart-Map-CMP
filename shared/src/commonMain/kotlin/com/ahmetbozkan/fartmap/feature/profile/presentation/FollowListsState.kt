package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError

/** My lists' two tabs (other-profiles screen `follow-lists.md`, decision 1). Someone else's page shows FOLLOWING only. */
enum class FollowTab(val wireName: String) {
    FOLLOWERS("followers"),
    FOLLOWING("following"),
    ;

    companion object {
        /** Unknown input (a restored route from an older build) opens Followers. */
        fun fromWire(raw: String?): FollowTab = entries.firstOrNull { it.wireName == raw } ?: FOLLOWERS
    }
}

/**
 * One person in a list. [displayName] and [avatarId] arrive from their public profile (null until then). [requested]
 * marks a request the viewer sent that hasn't been answered (decision 6); [busy] a write in flight on this row.
 */
data class PersonRow(
    val uid: String,
    val displayName: String? = null,
    val avatarId: String? = null,
    val requested: Boolean = false,
    val busy: Boolean = false,
)

/** One list: [loading] until its first snapshot, [failed] when none came in time (Retry). */
data class PeopleList(
    val loading: Boolean = true,
    val failed: Boolean = false,
    val rows: List<PersonRow> = emptyList(),
)

/** The confirm sheets (decisions 3 and 6): silent to the other person. */
sealed interface ListConfirm {
    val uid: String
    val name: String

    data class Remove(override val uid: String, override val name: String) : ListConfirm

    data class Unfollow(override val uid: String, override val name: String) : ListConfirm

    data class CancelRequest(override val uid: String, override val name: String) : ListConfirm
}

/**
 * The lists page. [mine] = the viewer's own two tabs; otherwise the opted-in Following list of [ownerName] (decision 7).
 * [requests] are a teen owner's pending requests (decision 4); [youngFans] the adult owner's anonymous teen fans
 * (decision 5, 0 hides the line). [showWhoIFollow] is the owner's ADR-0012 switch (decision 6); [viewerTeen] picks its
 * explainer (a teen's list opens to teens only).
 */
data class FollowListsState(
    val mine: Boolean = true,
    val ownerName: String? = null,
    val tab: FollowTab = FollowTab.FOLLOWERS,
    val followers: PeopleList = PeopleList(),
    val following: PeopleList = PeopleList(),
    val requests: List<PersonRow> = emptyList(),
    val youngFans: Int = 0,
    val followerCount: Int? = null,
    val followingCount: Int? = null,
    val showWhoIFollow: Boolean = false,
    val viewerTeen: Boolean = false,
    val offline: Boolean = false,
    val confirm: ListConfirm? = null,
    val seed: Int = 0,
)

sealed interface FollowListsAction {
    data object Back : FollowListsAction

    data object Refresh : FollowListsAction

    data object Retry : FollowListsAction

    data class SelectTab(val tab: FollowTab) : FollowListsAction

    data class OpenPerson(val uid: String) : FollowListsAction

    /** Remove on a Followers row. */
    data class RemoveTapped(val uid: String) : FollowListsAction

    /** The Following / Requested button on one of my Following rows. */
    data class FollowingTapped(val uid: String) : FollowListsAction

    data object ConfirmChange : FollowListsAction

    data object DismissConfirm : FollowListsAction

    data class Approve(val uid: String) : FollowListsAction

    data class Decline(val uid: String) : FollowListsAction

    data class SetShowWhoIFollow(val on: Boolean) : FollowListsAction
}

sealed interface FollowListsEvent {
    data object Close : FollowListsEvent

    data class OpenProfile(val uid: String) : FollowListsEvent

    /** A write needs a connection (decision 9). */
    data object NeedsConnection : FollowListsEvent

    /** A write failed online: a funny line with Retry ([retry] repeats it). */
    data class ActionFailed(val error: AppError, val retry: FollowListsAction) : FollowListsEvent
}
