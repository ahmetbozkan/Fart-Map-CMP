package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPeopleUpdate
import com.ahmetbozkan.fartmap.feature.settings.domain.ObserveBlockedPeople
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The block list and unblock (PRIV-01). The list follows the user's blocks live, so an unblock (or a block made
 * elsewhere) shows at once. The screen closes when the session leaves Active; the root leaves the shell then anyway.
 */
class BlockedPeopleViewModel(
    private val sessions: SessionRepository,
    private val observeBlockedPeople: ObserveBlockedPeople,
    private val safety: SafetyRepository,
) : StateViewModel<BlockedPeopleState, BlockedPeopleAction, BlockedPeopleEvent>(BlockedPeopleState()) {

    private var uid: String? = null
    private var listJob: Job? = null

    init {
        viewModelScope.launch {
            sessions.session
                // A transient Loading isn't a session end: only a resolved non-Active state closes the screen.
                .filter { it != SessionState.Loading }
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .collect { activeUid ->
                    uid = activeUid
                    if (activeUid == null) {
                        listJob?.cancel()
                        sendEvent(BlockedPeopleEvent.Close)
                    } else {
                        subscribe(activeUid)
                    }
                }
        }
    }

    override fun onAction(action: BlockedPeopleAction) {
        when (action) {
            is BlockedPeopleAction.UnblockTapped -> setState { copy(unblockPrompt = action.person) }
            BlockedPeopleAction.CancelUnblock -> setState { copy(unblockPrompt = null) }
            BlockedPeopleAction.ConfirmUnblock -> confirmUnblock()
            BlockedPeopleAction.Retry -> if (state.value.phase == BlockedPeoplePhase.ERROR) uid?.let(::subscribe)
            BlockedPeopleAction.Back -> sendEvent(BlockedPeopleEvent.Close)
        }
    }

    private fun subscribe(activeUid: String) {
        listJob?.cancel()
        setState { copy(phase = BlockedPeoplePhase.LOADING, people = emptyList(), unblockPrompt = null) }
        listJob = viewModelScope.launch {
            observeBlockedPeople(activeUid).collect { update ->
                when (update) {
                    is BlockedPeopleUpdate.Loaded -> setState {
                        copy(
                            phase = if (update.people.isEmpty()) BlockedPeoplePhase.EMPTY else BlockedPeoplePhase.LOADED,
                            people = update.people,
                            // A prompt for someone no longer blocked (unblocked elsewhere) closes.
                            unblockPrompt = unblockPrompt?.takeIf { prompt -> update.people.any { it.uid == prompt.uid } },
                        )
                    }
                    BlockedPeopleUpdate.Failed -> setState {
                        copy(phase = BlockedPeoplePhase.ERROR, people = emptyList(), unblockPrompt = null)
                    }
                }
            }
        }
    }

    private fun confirmUnblock() {
        val person = state.value.unblockPrompt ?: return
        val activeUid = uid ?: return
        setState { copy(unblockPrompt = null) }
        when (val result = safety.unblockUser(activeUid, person.uid)) {
            is AppResult.Success -> sendEvent(BlockedPeopleEvent.Unblocked)
            is AppResult.Failure -> sendEvent(BlockedPeopleEvent.ShowMessage(result.error))
        }
    }
}
