package com.ahmetbozkan.fartmap.feature.settings.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson

/**
 * Settings → Blocked people (STORY-01-07-02, PRIV-01). [people] is shown in [BlockedPeoplePhase.LOADED];
 * [unblockPrompt] is the person whose unblock confirmation is open.
 */
data class BlockedPeopleState(
    val phase: BlockedPeoplePhase = BlockedPeoplePhase.LOADING,
    val people: List<BlockedPerson> = emptyList(),
    val unblockPrompt: BlockedPerson? = null,
)

enum class BlockedPeoplePhase { LOADING, EMPTY, LOADED, ERROR }

sealed interface BlockedPeopleAction {
    data class UnblockTapped(val person: BlockedPerson) : BlockedPeopleAction

    data object ConfirmUnblock : BlockedPeopleAction

    data object CancelUnblock : BlockedPeopleAction

    data object Retry : BlockedPeopleAction

    data object Back : BlockedPeopleAction
}

sealed interface BlockedPeopleEvent {
    data object Close : BlockedPeopleEvent

    data object Unblocked : BlockedPeopleEvent

    data class ShowMessage(val error: AppError) : BlockedPeopleEvent
}
