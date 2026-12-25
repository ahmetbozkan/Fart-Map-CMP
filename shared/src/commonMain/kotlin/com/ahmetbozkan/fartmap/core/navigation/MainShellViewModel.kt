package com.ahmetbozkan.fartmap.core.navigation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.design.Motion
import com.ahmetbozkan.fartmap.core.domain.draft.SentLogRecovery
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.notifications.NOTIFICATION_CHOICE_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.profile.AVATAR_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.profile.streakBucket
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/** The one-time "link your account" question after a guest's log (ADR-0018 §3), inside the logged card. */
enum class LinkNudge { HIDDEN, VISIBLE, LINKING }

/** The one-time notification soft-ask after a log (ADR-0023), inside the logged card. ASKING: the OS prompt is up. */
enum class NotificationPrompt { HIDDEN, VISIBLE, ASKING }

/**
 * The logged confirmation card (`10-log-fart/screens/logged-confirmation.md`) for the fart just handed off.
 * [line] is [FIRST_LINE] on the user's first log, else a pool line `1..`[LINE_POOL_SIZE].
 */
data class LoggedConfirmation(val logged: LoggedFart, val line: Int) {
    companion object {
        const val FIRST_LINE = 0
        const val LINE_POOL_SIZE = 8

        /** How long a card without a question stays (the card's fade bar runs this long). */
        const val AUTO_HIDE_MS = 5_000
    }
}

/**
 * [consentPrompt]: the one-time "share crash reports and usage stats?" dialog (PRIV-03); it wins over everything.
 * [confirmation] is the logged card; at most one question grows out of it: the notification soft-ask
 * ([showNotificationPrompt]) or the link question ([showLinkNudge]).
 */
data class MainShellState(
    val linkNudge: LinkNudge = LinkNudge.HIDDEN,
    val consentPrompt: Boolean = false,
    val notificationPrompt: NotificationPrompt = NotificationPrompt.HIDDEN,
    val idleNudge: IdleNudge = IdleNudge.WAITING,
    val confirmation: LoggedConfirmation? = null,
    /** The share preview is open for [confirmation]'s fart; the card stays up without its countdown meanwhile. */
    val sharingLogged: Boolean = false,
) {
    /** "Pressure building?" above 💨 (ADR-0031): never over an app-wide dialog or the logged card. */
    val showIdleNudge: Boolean get() = idleNudge == IdleNudge.VISIBLE && !consentPrompt && confirmation == null
    val showLinkNudge: Boolean get() = !consentPrompt && confirmation != null && linkNudge != LinkNudge.HIDDEN
    val showNotificationPrompt: Boolean
        get() = !consentPrompt && confirmation != null && notificationPrompt != NotificationPrompt.HIDDEN

    /** Nothing of the shell's is over the map, so the starter pack offer may show (`starter-pack.md` decision 1). */
    val isCalm: Boolean
        get() = !consentPrompt && confirmation == null && !sharingLogged && !showIdleNudge

    /** A question's answer is running (the OS prompt is up, or linking): the card can't be dismissed. */
    val questionBusy: Boolean
        get() = linkNudge == LinkNudge.LINKING || notificationPrompt == NotificationPrompt.ASKING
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

    /** A fart was handed off from Log Fart: the logged card shows for it. */
    data class LogHandedOff(val logged: LoggedFart) : MainShellAction

    /** "Link Google" on the card's link question. */
    data object AcceptLinkNudge : MainShellAction

    /** "Ping me" on the card's notification soft-ask. */
    data object AcceptNotificationPrompt : MainShellAction

    /**
     * The card goes: "Not now", a swipe, a map tap, the log sheet opening. A showing soft-ask counts as "Not now";
     * ignored while an answer is running.
     */
    data object DismissConfirmation : MainShellAction

    /** "View" on the card: the fart's sheet opens and the card goes. */
    data object ViewLogged : MainShellAction

    /**
     * [Share] on the card ([open] true; share-fart screen decision 2): the share preview opens and the card's
     * auto-hide stops; ignored while the card asks its question. [open] false: the preview closed (shared or not),
     * and the card goes with it.
     */
    data class ShareLogged(val open: Boolean) : MainShellAction

    /**
     * Someone's profile was asked for (other-profiles screen decision 12): the author row on a fart's sheet or a list
     * row. The viewer's own uid goes to the Profile tab instead.
     */
    data class OpenUser(val uid: String, val source: AnalyticsEvent.ProfileSource) : MainShellAction

    /**
     * A tapped follow push (follow-graph decision 5): `notification_opened`, then someone's profile or my Followers
     * list (other-profiles lists decision 10).
     */
    data class SocialPushOpened(val link: SocialLink) : MainShellAction
}

sealed interface MainShellEvent {
    /** The server refused a fart write after the hand-off (rules, validation): "We couldn't post that one." */
    data object FartRejected : MainShellEvent

    /** The refused fart is the log sheet's draft again (logged-confirmation decision 5), with "Open". */
    data object FartRejectedRestored : MainShellEvent

    /** "View" on the logged card: the map opens [fartId]'s sheet. */
    data class OpenLogged(val fartId: String) : MainShellEvent

    /** The server refused an avatar change (STORY-01-07-05); the cache already rolled it back. */
    data object AvatarRejected : MainShellEvent

    /** A notification switch in Settings; it already shows the stored value again. */
    data object NotificationChoiceRejected : MainShellEvent

    data object LinkNudgeLinked : MainShellEvent

    /** The Google account already has its own Fart Map; the user stays a guest. */
    data object LinkNudgeConflict : MainShellEvent

    data class LinkNudgeFailed(val error: AppError) : MainShellEvent

    /** The consent answer couldn't be stored; collection stays off and the dialog returns on the next start. */
    data class ConsentSaveFailed(val error: AppError) : MainShellEvent

    /** Push someone's profile over the current tab. */
    data class OpenUserProfile(val uid: String, val source: AnalyticsEvent.ProfileSource) : MainShellEvent

    /** The viewer tapped their own name: the Profile tab. */
    data object OpenOwnProfile : MainShellEvent

    /** A "wants to follow you" / "new follower" push: my lists on the Followers tab. */
    data object OpenMyFollowers : MainShellEvent
}

/**
 * The app-level collector of [PendingWriteMonitor] (LocalData.md §3: one collector owns surfacing). Fart writes are
 * surfaced to the user (create.md step 10); every other rejection is already logged as `write_rejected`.
 *
 * It owns the logged card (`10-log-fart/screens/logged-confirmation.md`): after each hand-off the card shows a voice
 * line and fades after [AUTO_HIDE], unless a question grows out of it after [QUESTION_DELAY]. At most one question per
 * log, each once: the notification soft-ask first, then the link question; one that can't be asked now is skipped and
 * the next takes the slot. A refused fart becomes the draft again through [SentLogRecovery].
 *
 * The link question: shown at most once per user, only to a guest, and only after an online log (linking is
 * online-only and never queued). Cancelling, dismissing or failing never brings it back; Profile keeps its card.
 *
 * And the telemetry consent prompt (owner, issue #43): shown while the stored consent is UNDECIDED, answered once per
 * install; dismissing counts as "No thanks". While it shows, a hand-off neither spends the nudge key nor tracks
 * `account_link_prompted`, so the nudge comes after a later online log.
 *
 * The notification soft-ask (ADR-0023): once per install, after a log (online or queued), only while the OS
 * permission can still be asked, and never on the same hand-off as the link question.
 *
 * And the idle nudge (ADR-0031, explore-map app-shell): after `Motion.idleNudgeDelay` on the Map tab with no map activity it
 * shows "Pressure building?" above 💨, at most once per session (this view model lives as long as the shell). Once it
 * has shown, any map activity, leaving the Map tab, ✕ or 💨 ends it for the session.
 *
 * It also fires `streak_extended` (my-profile decision 19): the one app-wide observer of the server-kept streak, so the
 * Map HUD and Profile never double-count. The first value seen for a user only seeds it; a rise to 2 or more fires.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // one collaborator per shell concern (writes, session, prompts, drafts, stats)
class MainShellViewModel(
    writes: PendingWriteMonitor,
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val notifications: NotificationPermissionProvider,
    private val notificationPrompted: NotificationPromptMarker,
    private val analytics: AnalyticsTracker,
    private val sentLogs: SentLogRecovery,
    private val userStats: UserStatsRepository,
) : StateViewModel<MainShellState, MainShellAction, MainShellEvent>(MainShellState()) {

    init {
        viewModelScope.launch {
            var last: Int? = null
            sessions.session.map { it.uidOrNull() }.distinctUntilChanged()
                .flatMapLatest { uid ->
                    if (uid == null) {
                        flowOf(null)
                    } else {
                        userStats.observeOwnStats(uid).filterIsInstance<UserStatsUpdate.Loaded>()
                            .map<UserStatsUpdate.Loaded, Int?> { it.stats.currentStreak }
                            .onStart { emit(null) }
                    }
                }
                .collect { streak ->
                    val previous = last
                    last = streak
                    if (streak != null && extends(previous, streak)) {
                        analytics.track(AnalyticsEvent.StreakExtended(streakBucket(streak)))
                    }
                }
        }
    }

    init {
        viewModelScope.launch {
            writes.rejections.collect { rejected ->
                when {
                    rejected.op == FART_CREATE_OP -> onFartCreateRejected(rejected.key)
                    rejected.op.startsWith(FART_OP_PREFIX) -> sendEvent(MainShellEvent.FartRejected)
                    rejected.op == AVATAR_WRITE_OP -> sendEvent(MainShellEvent.AvatarRejected)
                    rejected.op == NOTIFICATION_CHOICE_WRITE_OP ->
                        sendEvent(MainShellEvent.NotificationChoiceRejected)
                }
            }
        }
    }

    private suspend fun onFartCreateRejected(fartId: String?) {
        // A busy question (OS prompt, linking) keeps its card: its own completion closes it.
        if (fartId != null && state.value.confirmation?.logged?.fartId == fartId) dismissConfirmation()
        // A fast refusal can beat the hand-off's local copy write by a few ms: look once more after a beat.
        val restored = fartId != null &&
            (sentLogs.restore(fartId) || restoreAfterABeat(fartId))
        sendEvent(if (restored) MainShellEvent.FartRejectedRestored else MainShellEvent.FartRejected)
    }

    private suspend fun restoreAfterABeat(fartId: String): Boolean {
        delay(RESTORE_RETRY)
        return sentLogs.restore(fartId)
    }

    init {
        // The card belongs to one user: sign-out or a user switch closes it. A visible link question belongs to one
        // guest session, so a link elsewhere closes it too.
        viewModelScope.launch {
            var uid = sessions.session.value.uidOrNull()
            sessions.session.collect { session ->
                val now = session.uidOrNull()
                val switched = now != uid
                uid = now
                if (switched || (!session.isGuest() && state.value.linkNudge == LinkNudge.VISIBLE)) closeCard()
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
            is MainShellAction.LogHandedOff -> onLogHandedOff(action.logged)
            MainShellAction.AcceptNotificationPrompt -> acceptNotificationPrompt()
            MainShellAction.AcceptLinkNudge -> acceptNudge()
            MainShellAction.DismissConfirmation -> dismissConfirmation()
            MainShellAction.ViewLogged -> viewLogged()
            is MainShellAction.ShareLogged -> onShareLogged(action.open)
            is MainShellAction.MapTabVisible -> onMapTabVisible(action.visible)
            MainShellAction.MapActivity -> onMapActivity()
            MainShellAction.MapCameraIdle -> restartIdleTimer()
            MainShellAction.DismissIdleNudge -> endIdleNudgeIfShown()
            is MainShellAction.OpenUser -> openUser(action.uid, action.source)
            is MainShellAction.SocialPushOpened -> onSocialPush(action.link)
        }
    }

    /** `notification_opened`, then the link's page: someone's profile or my Followers (only with an Active session). */
    private fun onSocialPush(link: SocialLink) {
        analytics.track(AnalyticsEvent.NotificationOpened(link.type))
        when (link) {
            is SocialLink.User -> openUser(link.uid, AnalyticsEvent.ProfileSource.PUSH)
            is SocialLink.Followers -> {
                if (sessions.session.value.uidOrNull() != null) sendEvent(MainShellEvent.OpenMyFollowers)
            }
        }
    }

    /** Only with an Active session; the uid was validated where it came from (a fart doc or a parsed link). */
    private fun openUser(uid: String, source: AnalyticsEvent.ProfileSource) {
        val own = sessions.session.value.uidOrNull() ?: return
        sendEvent(if (uid == own) MainShellEvent.OpenOwnProfile else MainShellEvent.OpenUserProfile(uid, source))
    }

    private var idleTimer: Job? = null
    private var onMapTab = false

    private fun onMapTabVisible(visible: Boolean) {
        onMapTab = visible
        if (visible) {
            restartIdleTimer()
        } else {
            endIdleNudgeIfShown()
            // The card lives in the Map tab's bottom slot: leaving the tab is leaving the card.
            dismissConfirmation()
        }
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

    private var cardJob: Job? = null
    private var lastPoolLine = 0

    // One coroutine per card, so a hand-off asks at most one question: the soft-ask first, else the link question.
    private fun onLogHandedOff(logged: LoggedFart) {
        if (state.value.questionBusy) return
        dismissConfirmation()
        cardJob = viewModelScope.launch {
            // An offline card shows its own line, so the signature line waits for the first online log.
            val first = !logged.queuedOffline && preferences.consumeFirstLogLine()
            val line = if (first) LoggedConfirmation.FIRST_LINE else nextPoolLine()
            setState { copy(confirmation = LoggedConfirmation(logged, line)) }
            delay(QUESTION_DELAY)
            if (!tryShowNotificationPrompt() && !tryShowNudge(logged.queuedOffline)) {
                delay(AUTO_HIDE - QUESTION_DELAY)
                setState { copy(confirmation = null) }
            }
        }
    }

    /** A pool line, never the one the last card showed. */
    private fun nextPoolLine(): Int {
        val pool = LoggedConfirmation.LINE_POOL_SIZE
        val next = if (lastPoolLine == 0) {
            Random.nextInt(pool) + 1
        } else {
            (lastPoolLine + Random.nextInt(pool - 1)) % pool + 1
        }
        lastPoolLine = next
        return next
    }

    private fun dismissConfirmation() {
        val current = state.value
        if (current.questionBusy) return
        if (current.notificationPrompt == NotificationPrompt.VISIBLE) {
            analytics.track(AnalyticsEvent.NotificationPermissionResult(granted = false))
        }
        closeCard()
    }

    private fun viewLogged() {
        val fartId = state.value.confirmation?.logged?.fartId ?: return
        if (state.value.questionBusy) return
        dismissConfirmation()
        sendEvent(MainShellEvent.OpenLogged(fartId))
    }

    private fun onShareLogged(open: Boolean) {
        if (!open) return closeCard()
        val current = state.value
        if (current.confirmation == null || current.showLinkNudge || current.showNotificationPrompt) return
        // Stops the countdown, and with it a question that hasn't grown out of the card yet.
        cardJob?.cancel()
        cardJob = null
        setState { copy(sharingLogged = true) }
    }

    private fun closeCard() {
        cardJob?.cancel()
        cardJob = null
        setState {
            copy(
                confirmation = null,
                sharingLogged = false,
                linkNudge = LinkNudge.HIDDEN,
                notificationPrompt = NotificationPrompt.HIDDEN,
            )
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

    private suspend fun tryShowNotificationPrompt(): Boolean {
        // The last check runs again after suspending. The key is spent by then: never nag.
        val show = notificationPromptCanShowNow() && notifications.status() == NotificationPermission.ASKABLE &&
            notificationPrompted.consume() && notificationPromptCanShowNow()
        if (show) {
            setState { copy(notificationPrompt = NotificationPrompt.VISIBLE) }
            analytics.track(AnalyticsEvent.NotificationPermissionPrompted)
        }
        return show
    }

    // A card to grow out of, no other question, and the consent known and not showing.
    private fun notificationPromptCanShowNow(): Boolean = onMapTab && consentKnown && !state.value.consentPrompt &&
        state.value.confirmation != null &&
        state.value.linkNudge == LinkNudge.HIDDEN && state.value.notificationPrompt == NotificationPrompt.HIDDEN

    private fun acceptNotificationPrompt() {
        if (state.value.notificationPrompt != NotificationPrompt.VISIBLE) return
        setState { copy(notificationPrompt = NotificationPrompt.ASKING) }
        viewModelScope.launch {
            val granted = notifications.request()
            // Only this question's card: a sign-out meanwhile already closed it (and a new one may be up).
            if (state.value.notificationPrompt == NotificationPrompt.ASKING) closeCard()
            analytics.track(AnalyticsEvent.NotificationPermissionResult(granted))
        }
    }

    // Only a guest, on the card, with no question yet, once the consent is known and its prompt isn't showing.
    private fun nudgeCanShowNow(): Boolean = state.value.linkNudge == LinkNudge.HIDDEN &&
        state.value.notificationPrompt == NotificationPrompt.HIDDEN && state.value.confirmation != null &&
        onMapTab && consentKnown && !state.value.consentPrompt && sessions.session.value.isGuest()

    private fun acceptNudge() {
        if (state.value.linkNudge != LinkNudge.VISIBLE || !sessions.session.value.isGuest()) return
        setState { copy(linkNudge = LinkNudge.LINKING) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            if (state.value.linkNudge == LinkNudge.LINKING) closeCard()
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
        const val FART_CREATE_OP = "fart.create"
        val QUESTION_DELAY = 1_500.milliseconds
        val AUTO_HIDE = LoggedConfirmation.AUTO_HIDE_MS.milliseconds
        val RESTORE_RETRY = 1_000.milliseconds
    }
}

private fun SessionState.uidOrNull(): String? = (this as? SessionState.Active)?.uid

/** A streak of 1 is a start, not an extension. */
private const val MIN_EXTENDED_STREAK = 2

/** The streak rose since the last value seen (a first value only seeds it). */
private fun extends(previous: Int?, streak: Int): Boolean =
    previous != null && streak > previous && streak >= MIN_EXTENDED_STREAK
