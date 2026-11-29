package com.ahmetbozkan.fartmap.feature.rank.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Follows the signed-in user's counters live (cache first, so offline shows the last numbers). A new uid starts over
 * at Loading; a resolved non-Active session stops listening. The guest link flow is the Profile tab's (ADR-0018 §3).
 */
class RankViewModel(
    private val sessions: SessionRepository,
    private val userStats: UserStatsRepository,
) : StateViewModel<RankState, RankAction, RankEvent>(RankState()) {

    private var uid: String? = null
    private var statsJob: Job? = null

    init {
        viewModelScope.launch {
            sessions.session
                // A transient Loading isn't a session change.
                .filter { it != SessionState.Loading }
                .map { it as? SessionState.Active }
                .distinctUntilChanged()
                .collect { active ->
                    setState { copy(canLink = active?.kind == SessionState.Kind.ANONYMOUS) }
                    val activeUid = active?.uid
                    if (activeUid != uid) {
                        uid = activeUid
                        if (activeUid == null) stopListening() else subscribe(activeUid)
                    }
                }
        }
    }

    override fun onAction(action: RankAction) {
        when (action) {
            RankAction.Retry -> if (state.value.phase == RankPhase.ERROR) uid?.let(::subscribe)
            RankAction.LinkGoogle -> linkGoogle()
        }
    }

    private fun subscribe(activeUid: String) {
        statsJob?.cancel()
        setState { copy(phase = RankPhase.LOADING, stats = null) }
        statsJob = viewModelScope.launch {
            userStats.observeOwnStats(activeUid).collect { update ->
                when (update) {
                    is UserStatsUpdate.Loaded -> setState {
                        copy(phase = if (update.stats.isEmpty) RankPhase.EMPTY else RankPhase.LOADED, stats = update.stats)
                    }
                    UserStatsUpdate.Failed -> setState { copy(phase = RankPhase.ERROR, stats = null) }
                }
            }
        }
    }

    private fun stopListening() {
        statsJob?.cancel()
        statsJob = null
        setState { copy(phase = RankPhase.LOADING, stats = null) }
    }

    private fun linkGoogle() {
        if (state.value.linking || !state.value.canLink) return
        setState { copy(linking = true) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(linking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) sendEvent(RankEvent.Linked)
                is AppResult.Failure -> sendEvent(failureEvent(result.error))
            }
        }
    }

    private fun failureEvent(error: AppError): RankEvent =
        if (error == AppError.Conflict) RankEvent.LinkConflict else RankEvent.ShowMessage(error)
}
