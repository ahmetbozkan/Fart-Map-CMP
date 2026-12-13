package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.reaction.ObservedReaction
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionRepository
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * The caller's own reaction on one fart: [own] is null when none (SOCIAL-01, STORY-01-05-02). [isKnown] is false while
 * the read has failed; taps are ignored then, so a guess is never written (fail closed). [counted] is the reaction the
 * server's counts are known to include; while [catchingUp], the counts shown move the user's one vote from [counted]
 * to [own] at once, instead of waiting seconds for the counter trigger (owner test).
 */
data class ReactionsState(
    val own: ReactionType? = null,
    val isKnown: Boolean = true,
    val counted: ReactionType? = null,
    val catchingUp: Boolean = false,
) {
    /** The server's [breakdown] with the user's pending change applied. Display only: the server stays the count. */
    fun applyTo(breakdown: Map<ReactionType, Int>): Map<ReactionType, Int> {
        if (!catchingUp || counted == own) return breakdown
        val shown = breakdown.toMutableMap()
        counted?.let { shown[it] = ((shown[it] ?: 0) - 1).coerceAtLeast(0) }
        own?.let { shown[it] = (shown[it] ?: 0) + 1 }
        return shown
    }
}

sealed interface ReactionsAction {
    /** A reaction chip was tapped: the active one removes it, another one replaces it. */
    data class Toggle(val type: ReactionType) : ReactionsAction

    /** The fart's server counts changed (the sheet passes each new value). */
    data class CountsChanged(val breakdown: Map<ReactionType, Int>) : ReactionsAction
}

/**
 * Drives the reaction bar of one open fart (keyed by [fartId] in Koin, so each sheet has its own instance).
 * - Optimistic: a tap sets [ReactionsState.own] at once and sends the write. The write is launched in the app write
 *   scope, so the local cache shows it immediately; the observed reaction then confirms it or reverts it.
 * - Silent rollback: a rejected write reverts the observed value through the listener. A write rejected before it is
 *   sent (validation) restores the previous value here and logs the outcome; nothing is shown to the user.
 * - Counts are not handled here: they come from the fart's parent doc (the trigger keeps them; SOCIAL-01).
 * - No Active session, no reaction: the bar is inert until a user exists (the sheet is only reachable on the map).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReactionsViewModel(
    private val fartId: String,
    /** The fart is the caller's own: the `is_own_fart` analytics flag only. */
    private val isOwnFart: Boolean,
    private val repository: ReactionRepository,
    private val sessions: SessionRepository,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
) : StateViewModel<ReactionsState, ReactionsAction, Nothing>(ReactionsState()) {

    private var latestCounts: Map<ReactionType, Int>? = null

    /** Votes written but not yet in the server counts, oldest first; each counter run takes the oldest. */
    private val unconfirmed = ArrayDeque<ReactionType?>()
    private var catchUpTimeout: Job? = null

    private val uid = sessions.session.map { (it as? SessionState.Active)?.uid }

    init {
        viewModelScope.launch {
            uid.distinctUntilChanged()
                .flatMapLatest { uid ->
                    uid?.let { repository.observeOwnReaction(it, fartId) }
                        ?: flowOf(ObservedReaction.Known(null))
                }
                .collect { observed ->
                    setState {
                        when (observed) {
                            // Outside a pending change, what the server holds is what its counts include.
                            is ObservedReaction.Known -> copy(
                                own = observed.type,
                                isKnown = true,
                                counted = if (catchingUp) counted else observed.type,
                            )
                            ObservedReaction.Unknown -> copy(own = null, isKnown = false, catchingUp = false)
                        }
                    }
                }
        }
    }

    override fun onAction(action: ReactionsAction) {
        when (action) {
            is ReactionsAction.Toggle -> toggle(action.type)
            is ReactionsAction.CountsChanged -> onCounts(action.breakdown)
        }
    }

    private fun toggle(type: ReactionType) {
        val user = (sessions.session.value as? SessionState.Active)?.uid ?: return
        // Unknown state: the tap would be a guess (remove or replace?), so it is not sent.
        if (!state.value.isKnown) return
        val previous = state.value.own
        val next = if (previous == type) null else type
        setState { copy(own = next, catchingUp = true) }
        val result = repository.setReaction(user, fartId, next)
        if (result is AppResult.Success) {
            unconfirmed.addLast(next)
            restartCatchUpTimeout()
            analytics.track(
                if (next != null) {
                    AnalyticsEvent.ReactionGiven(next, isOwnFart)
                } else {
                    AnalyticsEvent.ReactionRemoved(type, isOwnFart)
                },
            )
        } else if (result is AppResult.Failure) {
            setState { copy(own = previous, catchingUp = unconfirmed.isNotEmpty()) }
            logger.warn(
                feature = FEATURE,
                operation = "set_reaction",
                event = "reaction_rejected_locally",
                error = result.error,
            )
        }
    }

    /**
     * A change in the server counts while votes are unconfirmed means the counter ran for the oldest one: from here the
     * counts include that vote. (Someone else's reaction landing first is taken as ours; the timeout or the next change
     * corrects it.)
     */
    private fun onCounts(breakdown: Map<ReactionType, Int>) {
        val previous = latestCounts
        latestCounts = breakdown
        if (previous == null || previous == breakdown || unconfirmed.isEmpty()) return
        val confirmed = unconfirmed.removeFirst()
        if (unconfirmed.isEmpty()) {
            catchUpTimeout?.cancel()
            setState { copy(counted = own, catchingUp = false) }
        } else {
            setState { copy(counted = confirmed) }
        }
    }

    /** A counter that never visibly runs (slow, failed, or netted out by someone else) can't hold a guess forever. */
    private fun restartCatchUpTimeout() {
        catchUpTimeout?.cancel()
        catchUpTimeout = viewModelScope.launch {
            delay(CATCH_UP_TIMEOUT)
            unconfirmed.clear()
            setState { copy(counted = own, catchingUp = false) }
        }
    }

    private companion object {
        const val FEATURE = "map"

        /** How long the shown counts may lead the server's before they fall back to them. */
        val CATCH_UP_TIMEOUT = 8.seconds
    }
}
