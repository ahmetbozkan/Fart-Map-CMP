package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPeopleUpdate
import com.ahmetbozkan.fartmap.feature.settings.domain.ObserveBlockedPeople
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The block list and unblock (PRIV-01). The list follows the user's blocks live, so an unblock (or a block made
 * elsewhere) shows at once. The screen closes when the session leaves Active; the root leaves the shell then anyway.
 */
class BlockedPeopleViewModel(
    private val sessions: SessionRepository,
    private val observeBlockedPeople: ObserveBlockedPeople,
    private val safety: SafetyRepository,
    private val network: NetworkStatus,
) : StateViewModel<BlockedPeopleState, BlockedPeopleAction, BlockedPeopleEvent>(BlockedPeopleState()) {

    private var uid: String? = null
    private var listJob: Job? = null

    /** The server has answered since the last [subscribe]: only then does an empty list mean that nobody is blocked. */
    private var confirmed = false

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
            is BlockedPeopleAction.OpenPerson ->
                if (action.person.displayName != null) sendEvent(BlockedPeopleEvent.OpenProfile(action.person.uid))
            is BlockedPeopleAction.UnblockTapped -> setState { copy(unblockPrompt = action.person) }
            BlockedPeopleAction.CancelUnblock -> setState { copy(unblockPrompt = null) }
            BlockedPeopleAction.ConfirmUnblock -> confirmUnblock()
            BlockedPeopleAction.Retry -> if (state.value.phase == BlockedPeoplePhase.ERROR) uid?.let(::subscribe)
            BlockedPeopleAction.Back -> sendEvent(BlockedPeopleEvent.Close)
        }
    }

    private fun subscribe(activeUid: String) {
        listJob?.cancel()
        confirmed = false
        setState { BlockedPeopleState() }
        listJob = viewModelScope.launch {
            launch {
                delay(ANSWER_TIMEOUT)
                setState { if (phase == BlockedPeoplePhase.LOADING) copy(phase = BlockedPeoplePhase.UNKNOWN) else this }
            }
            observeBlockedPeople(activeUid).collect { update ->
                when (update) {
                    is BlockedPeopleUpdate.Loaded -> show(update)
                    BlockedPeopleUpdate.Failed -> setState {
                        BlockedPeopleState(phase = BlockedPeoplePhase.ERROR)
                    }
                }
            }
        }
    }

    private fun show(update: BlockedPeopleUpdate.Loaded) {
        val offline = update.fromCache && !network.isOnline()
        if (!update.fromCache) confirmed = true
        setState {
            copy(
                phase = when {
                    update.people.isNotEmpty() -> BlockedPeoplePhase.LOADED
                    confirmed -> BlockedPeoplePhase.EMPTY
                    // An empty phone copy proves nothing: online, the server's answer (or the timeout) follows. After
                    // rows were shown the timeout may be over, so the page doesn't wait again.
                    offline || phase != BlockedPeoplePhase.LOADING -> BlockedPeoplePhase.UNKNOWN
                    else -> BlockedPeoplePhase.LOADING
                },
                people = update.people,
                // A prompt for someone no longer blocked (unblocked elsewhere) closes.
                unblockPrompt = unblockPrompt?.takeIf { prompt -> update.people.any { it.uid == prompt.uid } },
                offline = offline,
            )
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

    companion object {
        /** How long the page waits for an answer before saying that it can't check. */
        val ANSWER_TIMEOUT = 10.seconds
    }
}
