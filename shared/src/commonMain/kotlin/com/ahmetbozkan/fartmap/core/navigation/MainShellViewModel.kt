package com.ahmetbozkan.fartmap.core.navigation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.design.Motion
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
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
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one-time "link your account" nudge after a guest's first log (ADR-0018 §3). */
enum class LinkNudge { HIDDEN, VISIBLE, LINKING }

/** The one-time notification soft-ask after a log (ADR-0023). ASKING: the OS prompt is up. */
enum class NotificationPrompt { HIDDEN, VISIBLE, ASKING }

/**
 * [consentPrompt]: the one-time "share crash reports and usage stats?" dialog (PRIV-03). It wins over the link nudge,
 * which is drawn only when [showLinkNudge] is true. The notification soft-ask comes last ([showNotificationPrompt]):
 * at most one shell dialog at a time.
 */
data class MainShellState(
    val linkNudge: LinkNudge = LinkNudge.HIDDEN,
    val consentPrompt: Boolean = false,
    val notificationPrompt: NotificationPrompt = NotificationPrompt.HIDDEN,
    val idleNudge: IdleNudge = IdleNudge.WAITING,
) {
    /** "Pressure building?" above 💨 (ADR-0031): never over an app-wide dialog. */
    val showIdleNudge: Boolean get() = idleNudge == IdleNudge.VISIBLE && !consentPrompt
    val showLinkNudge: Boolean get() = !consentPrompt && linkNudge != LinkNudge.HIDDEN
    val showNotificationPrompt: Boolean
        get() = !consentPrompt && linkNudge == LinkNudge.HIDDEN && notificationPrompt == NotificationPrompt.VISIBLE
}

/** The idle nudge's life in one session: waiting for ~20 s of map idle, showing, or done for good. */
enum class IdleNudge { WAITING, VISIBLE, DONE }

sealed interface MainShellAction {
    /** The Map tab became the shown tab ([visible] true) or another tab or pushed screen took over. */
    data class MapTabVisible(val visible: Boolean) : MainShellAction

    /** The user touched the map: the idle clock restarts, and a showing nudge is done. */
    data object MapActivity : MainShellAction

    /**
     * The map camera came to rest. It may be the app's own move (first fix, "View on Map"), so it only restarts a
     * waiting clock and never ends a showing nudge. It covers platforms where map touches bypass Compose.
     */
    data object MapCameraIdle : MainShellAction

    /** ✕ on the idle nudge, or 💨 pressed while it shows. */
    data object DismissIdleNudge : MainShellAction

    /** "Sure, share" ([granted] true) or "No thanks" / dismiss ([granted] false). */
    data class AnswerConsent(val granted: Boolean) : MainShellAction

    /** A fart was handed off from Log Fart; [queuedOffline] is true when there is no connection yet. */
    data class LogHandedOff(val queuedOffline: Boolean) : MainShellAction

    data object AcceptLinkNudge : MainShellAction

    data object DismissLinkNudge : MainShellAction

    /** "Ping me" on the notification soft-ask. */
    data object AcceptNotificationPrompt : MainShellAction

    /** "Not now" or dismiss on the notification soft-ask; the OS prompt stays unused. */
    data object DismissNotificationPrompt : MainShellAction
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
 *
 * Last in line, the notification soft-ask (ADR-0023): once per install, after a log (online or queued), only while the
 * OS permission can still be asked, and never on the same hand-off as the nudge.
 *
 * And the idle nudge (ADR-0031, explore-map app-shell): after `Motion.idleNudgeDelay` on the Map tab with no map activity it
 * shows "Pressure building?" above 💨, at most once per session (this view model lives as long as the shell). Once it
 * has shown, any map activity, leaving the Map tab, ✕ or 💨 ends it for the session.
 */
class MainShellViewModel(
    writes: PendingWriteMonitor,
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val notifications: NotificationPermissionProvider,
    private val notificationPrompted: NotificationPromptMarker,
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
            is MainShellAction.LogHandedOff -> onLogHandedOff(action.queuedOffline)
            MainShellAction.AcceptNotificationPrompt -> acceptNotificationPrompt()
            MainShellAction.DismissNotificationPrompt -> dismissNotificationPrompt()
            MainShellAction.AcceptLinkNudge -> acceptNudge()
            MainShellAction.DismissLinkNudge -> {
                if (state.value.linkNudge == LinkNudge.VISIBLE) setState { copy(linkNudge = LinkNudge.HIDDEN) }
            }
            is MainShellAction.MapTabVisible -> onMapTabVisible(action.visible)
            MainShellAction.MapActivity -> onMapActivity()
            MainShellAction.MapCameraIdle -> restartIdleTimer()
            MainShellAction.DismissIdleNudge -> endIdleNudgeIfShown()
        }
    }

    private var idleTimer: Job? = null
    private var onMapTab = false

    private fun onMapTabVisible(visible: Boolean) {
        onMapTab = visible
        if (visible) restartIdleTimer() else endIdleNudgeIfShown()
    }

    private fun onMapActivity() {
        endIdleNudgeIfShown()
        restartIdleTimer()
    }

    private fun restartIdleTimer() {
        idleTimer?.cancel()
        if (!onMapTab || state.value.idleNudge != IdleNudge.WAITING) return
        idleTimer = viewModelScope.launch {
            delay(Motion.idleNudgeDelay)
            if (onMapTab && state.value.idleNudge == IdleNudge.WAITING) setState { copy(idleNudge = IdleNudge.VISIBLE) }
        }
    }

    /** Ends a showing nudge for the session; one that hasn't shown yet just stops its clock off the Map tab. */
    private fun endIdleNudgeIfShown() {
        when {
            state.value.idleNudge == IdleNudge.VISIBLE -> {
                idleTimer?.cancel()
                setState { copy(idleNudge = IdleNudge.DONE) }
            }
            !onMapTab -> idleTimer?.cancel()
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

    // One coroutine, so a hand-off opens at most one dialog: the link nudge first, else the notification soft-ask.
    private fun onLogHandedOff(queuedOffline: Boolean) {
        viewModelScope.launch {
            if (!tryShowNudge(queuedOffline)) tryShowNotificationPrompt()
        }
    }

    private suspend fun tryShowNudge(queuedOffline: Boolean): Boolean {
        // The key is spent before the dialog shows: a kill in between loses the nudge (never-nag is the safe side).
        // The same goes for a consent prompt that appeared meanwhile: no prompt event for a dialog nobody sees.
        val show = !queuedOffline && nudgeCanShowNow() && preferences.consumeAccountLinkNudge() &&
            sessions.session.value.isGuest() && !state.value.consentPrompt
        if (show) {
            setState { copy(linkNudge = LinkNudge.VISIBLE) }
            analytics.track(AnalyticsEvent.AccountLinkPrompted(AnalyticsEvent.LinkProvider.GOOGLE))
        }
        return show
    }

    private suspend fun tryShowNotificationPrompt() {
        // The last check runs again after suspending. The key is spent by then: never nag.
        val show = notificationPromptCanShowNow() && notifications.status() == NotificationPermission.ASKABLE &&
            notificationPrompted.consume() && notificationPromptCanShowNow()
        if (show) {
            setState { copy(notificationPrompt = NotificationPrompt.VISIBLE) }
            analytics.track(AnalyticsEvent.NotificationPermissionPrompted)
        }
    }

    // No other shell dialog, and the consent is known.
    private fun notificationPromptCanShowNow(): Boolean = consentKnown && !state.value.consentPrompt &&
        state.value.linkNudge == LinkNudge.HIDDEN && state.value.notificationPrompt == NotificationPrompt.HIDDEN

    private fun acceptNotificationPrompt() {
        if (state.value.notificationPrompt != NotificationPrompt.VISIBLE) return
        setState { copy(notificationPrompt = NotificationPrompt.ASKING) }
        viewModelScope.launch {
            val granted = notifications.request()
            setState { copy(notificationPrompt = NotificationPrompt.HIDDEN) }
            analytics.track(AnalyticsEvent.NotificationPermissionResult(granted))
        }
    }

    private fun dismissNotificationPrompt() {
        if (state.value.notificationPrompt != NotificationPrompt.VISIBLE) return
        setState { copy(notificationPrompt = NotificationPrompt.HIDDEN) }
        analytics.track(AnalyticsEvent.NotificationPermissionResult(granted = false))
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
