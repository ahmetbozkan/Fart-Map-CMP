package com.ahmetbozkan.fartmap.core.navigation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.profile.AVATAR_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.write.PendingWriteMonitor
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.launch

/** The one-time "link your account" nudge after a guest's first log (ADR-0018 §3). */
enum class LinkNudge { HIDDEN, VISIBLE, LINKING }

/**
 * [consentPrompt]: the one-time "share crash reports and usage stats?" dialog (PRIV-03). It wins over the link nudge,
 * which is drawn only when [showLinkNudge] is true.
 */
data class MainShellState(
    val linkNudge: LinkNudge = LinkNudge.HIDDEN,
    val consentPrompt: Boolean = false,
) {
    val showLinkNudge: Boolean get() = !consentPrompt && linkNudge != LinkNudge.HIDDEN
}

sealed interface MainShellAction {
    /** "Sure, share" ([granted] true) or "No thanks" / dismiss ([granted] false). */
    data class AnswerConsent(val granted: Boolean) : MainShellAction

    /** A fart was handed off from Log Fart; [queuedOffline] is true when there is no connection yet. */
    data class LogHandedOff(val queuedOffline: Boolean) : MainShellAction

    data object AcceptLinkNudge : MainShellAction

    data object DismissLinkNudge : MainShellAction
}

sealed interface MainShellEvent {
    /** The server refused a fart write after the hand-off (rules, validation): "We couldn't post that one." */
    data object FartRejected : MainShellEvent

    /** The server refused an avatar change (STORY-01-07-05); the cache already rolled it back. */
    data object AvatarRejected : MainShellEvent

    data object LinkNudgeLinked : MainShellEvent

    /** The Google account already has its own Fart Map; the user stays a guest. */
    data object LinkNudgeConflict : MainShellEvent

    data class LinkNudgeFailed(val error: AppError) : MainShellEvent

    /** The consent answer couldn't be stored; collection stays off and the dialog returns on the next start. */
    data class ConsentSaveFailed(val error: AppError) : MainShellEvent
}

/**
 * The app-level collector of [PendingWriteMonitor] (LocalData.md §3: one collector owns surfacing). Fart writes are
 * surfaced to the user (create.md step 10); every other rejection is already logged as `write_rejected`.
 *
 * It also owns the link nudge: shown at most once per user, only to a guest, and only after an online log (linking is
 * online-only and never queued). Cancelling, dismissing or failing never brings it back; Profile keeps its card.
 *
 * And the telemetry consent prompt (owner, issue #43): shown while the stored consent is UNDECIDED, answered once per
 * install; dismissing counts as "No thanks". While it shows, a hand-off neither spends the nudge key nor tracks
 * `account_link_prompted`, so the nudge comes after a later online log.
 */
class MainShellViewModel(
    writes: PendingWriteMonitor,
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val analytics: AnalyticsTracker,
) : StateViewModel<MainShellState, MainShellAction, MainShellEvent>(MainShellState()) {

    init {
        viewModelScope.launch {
            writes.rejections.collect { rejected ->
                when {
                    rejected.op.startsWith(FART_OP_PREFIX) -> sendEvent(MainShellEvent.FartRejected)
                    rejected.op == AVATAR_WRITE_OP -> sendEvent(MainShellEvent.AvatarRejected)
                }
            }
        }
    }

    init {
        // A visible nudge belongs to one guest session: sign-out, a link elsewhere or a user switch hides it.
        viewModelScope.launch {
            sessions.session.collect { session ->
                if (!session.isGuest() && state.value.linkNudge == LinkNudge.VISIBLE) {
                    setState { copy(linkNudge = LinkNudge.HIDDEN) }
                }
            }
        }
    }

    // Set once the user answered in this process, so a failed write can't bring the dialog straight back.
    private var consentAnswered = false

    // False until the stored consent is first read: a hand-off before that can't know whether the prompt will show.
    private var consentKnown = false

    init {
        viewModelScope.launch {
            preferences.telemetryConsent.collect { consent ->
                consentKnown = true
                val prompt = consent == TelemetryConsent.UNDECIDED && !consentAnswered
                if (prompt != state.value.consentPrompt) setState { copy(consentPrompt = prompt) }
            }
        }
    }

    override fun onAction(action: MainShellAction) {
        when (action) {
            is MainShellAction.AnswerConsent -> answerConsent(action.granted)
            is MainShellAction.LogHandedOff -> maybeShowNudge(action.queuedOffline)
            MainShellAction.AcceptLinkNudge -> acceptNudge()
            MainShellAction.DismissLinkNudge -> {
                if (state.value.linkNudge == LinkNudge.VISIBLE) setState { copy(linkNudge = LinkNudge.HIDDEN) }
            }
        }
    }

    private fun answerConsent(granted: Boolean) {
        if (!state.value.consentPrompt) return
        consentAnswered = true
        setState { copy(consentPrompt = false) }
        viewModelScope.launch {
            val result = preferences.setTelemetryConsent(granted)
            if (result is AppResult.Failure) sendEvent(MainShellEvent.ConsentSaveFailed(result.error))
        }
    }

    private fun maybeShowNudge(queuedOffline: Boolean) {
        if (queuedOffline || !nudgeCanShowNow()) return
        viewModelScope.launch {
            if (!preferences.consumeAccountLinkNudge()) return@launch
            // The key is spent before the dialog shows: a kill in between loses the nudge (never-nag is the safe side).
            // The same goes for a consent prompt that appeared meanwhile: no prompt event for a dialog nobody sees.
            if (!sessions.session.value.isGuest() || state.value.consentPrompt) return@launch
            setState { copy(linkNudge = LinkNudge.VISIBLE) }
            analytics.track(AnalyticsEvent.AccountLinkPrompted(AnalyticsEvent.LinkProvider.GOOGLE))
        }
    }

    // Only a guest, with no nudge yet, once the consent is known and its prompt isn't showing.
    private fun nudgeCanShowNow(): Boolean = state.value.linkNudge == LinkNudge.HIDDEN &&
        consentKnown && !state.value.consentPrompt && sessions.session.value.isGuest()

    private fun acceptNudge() {
        if (state.value.linkNudge != LinkNudge.VISIBLE || !sessions.session.value.isGuest()) return
        setState { copy(linkNudge = LinkNudge.LINKING) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(linkNudge = LinkNudge.HIDDEN) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) {
                    analytics.track(AnalyticsEvent.AccountLinked(AnalyticsEvent.LinkProvider.GOOGLE))
                    sendEvent(MainShellEvent.LinkNudgeLinked)
                }
                // A failure for a session that is gone is not the next session's news.
                is AppResult.Failure -> if (sessions.session.value.isGuest()) sendEvent(failureEvent(result.error))
            }
        }
    }

    private fun failureEvent(error: AppError): MainShellEvent =
        if (error == AppError.Conflict) MainShellEvent.LinkNudgeConflict else MainShellEvent.LinkNudgeFailed(error)

    private fun SessionState.isGuest() = this is SessionState.Active && kind == SessionState.Kind.ANONYMOUS

    private companion object {
        const val FART_OP_PREFIX = "fart."
    }
}
