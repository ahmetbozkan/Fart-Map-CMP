package com.ahmetbozkan.fartmap.feature.settings.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson

/**
 * Settings → Blocked people (STORY-01-07-02, PRIV-01). [people] is shown in [BlockedPeoplePhase.LOADED];
 * [unblockPrompt] is the person whose unblock confirmation is open; [offline] is the banner over a list from the phone.
 */
data class BlockedPeopleState(
    val phase: BlockedPeoplePhase = BlockedPeoplePhase.LOADING,
    val people: List<BlockedPerson> = emptyList(),
    val unblockPrompt: BlockedPerson? = null,
    val offline: Boolean = false,
)

enum class BlockedPeoplePhase {
    LOADING,

    /** Nobody is blocked, going by a list the server has confirmed since the page opened. */
    EMPTY,
    LOADED,

    /** Nothing on the phone and no server answer: it never claims that nobody is blocked. Recovers by itself. */
    UNKNOWN,
    ERROR,
}

sealed interface BlockedPeopleAction {
    /** A row: their profile's blocked card. Only someone whose profile could be read. */
    data class OpenPerson(val person: BlockedPerson) : BlockedPeopleAction

    data class UnblockTapped(val person: BlockedPerson) : BlockedPeopleAction

    data object ConfirmUnblock : BlockedPeopleAction

    data object CancelUnblock : BlockedPeopleAction

    data object Retry : BlockedPeopleAction

    data object Back : BlockedPeopleAction
}

sealed interface BlockedPeopleEvent {
    data object Close : BlockedPeopleEvent

    data class OpenProfile(val uid: String) : BlockedPeopleEvent

    data object Unblocked : BlockedPeopleEvent

    data class ShowMessage(val error: AppError) : BlockedPeopleEvent
}
