package com.ahmetbozkan.fartmap.core.presentation.firstmap

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * [showsHint]: the bubble above 💨. [asksForStats]: the sheet with the stats question is up. [isStatsDue]: it shows at
 * the next settled moment, or is up. [isHintSession]: the first session on the map of this install, or the one in which
 * the hint showed.
 */
data class FirstMapState(
    val showsHint: Boolean = false,
    val asksForStats: Boolean = false,
    val isStatsDue: Boolean = false,
    val isHintSession: Boolean = false,
) {
    /** "Pressure building?" waits for the next session, or for the question. */
    val holdsIdleNudge: Boolean get() = isHintSession || isStatsDue
}

sealed interface FirstMapAction {
    /** The map has rested with nothing open on it, and no starter pack is due ([isSettled] true), or no longer. */
    data class SettledChanged(val isSettled: Boolean) : FirstMapAction

    /** The camera came to rest: the map is there, or was moved (iOS map gestures never reach Compose). */
    data object CameraRested : FirstMapAction

    /** Any touch in the shell. */
    data object Touched : FirstMapAction

    /** A fart's sheet opened on the map, or closed again. */
    data class FartOpenChanged(val isOpen: Boolean) : FirstMapAction

    data object LogOpened : FirstMapAction

    data object Logged : FirstMapAction

    /** The starter pack sheet slid up: the stats question waits until next time. */
    data object StarterOffered : FirstMapAction

    /** The app came to the front, or left it. */
    data class ForegroundChanged(val isInFront: Boolean) : FirstMapAction

    /** "Sure, share" ([granted]), or "No thanks" and every other way to close the sheet. */
    data class AnswerStats(val granted: Boolean) : FirstMapAction
}

sealed interface FirstMapEvent {
    /** The answer couldn't be stored; collection stays off and the question returns on the next start. */
    data class SaveFailed(val error: AppError) : FirstMapEvent
}

/**
 * What a new person meets on the map (`09-first-run/screens/first-map.md`): the one-time hint at 💨 and, once they have
 * looked around, the question about crash reports and usage stats (PRIV-03). Never both, and only on a settled map.
 *
 * The question comes after a fart was closed or a log, or next time: a fresh start, or a return after [AWAY].
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class FirstMapViewModel(
    sessions: SessionRepository,
    userStats: UserStatsRepository,
    private val preferences: PreferencesRepository,
    private val clock: Clock,
) : StateViewModel<FirstMapState, FirstMapAction, FirstMapEvent>(FirstMapState()) {
    private var isSettled = false
    private var isMapThere = false
    private var isHintDue = false
    private var hasNoFarts = false
    private var isUndecided = false

    /** Answered in this process, so a failed write can't bring the question straight back. */
    private var isAnswered = false
    private var hasLookedAround = false
    private var isNextTime = false
    private var waitsForNextTime = false
    private var isFartOpen = false
    private var leftAt: Instant? = null

    init {
        viewModelScope.launch {
            isHintDue = preferences.isMapHintDue()
            val isFirstVisit = preferences.consumeFirstMapVisit()
            isNextTime = isNextTime || !isFirstVisit
            if (isFirstVisit) setState { copy(isHintSession = true) }
            showNext()
        }
        viewModelScope.launch {
            preferences.telemetryConsent.collect {
                isUndecided = it == TelemetryConsent.UNDECIDED
                showNext()
            }
        }
        viewModelScope.launch {
            sessions.session.map { (it as? SessionState.Active)?.uid }.distinctUntilChanged()
                .flatMapLatest { uid ->
                    if (uid == null) {
                        flowOf(false)
                    } else {
                        userStats.observeOwnStats(uid).filterIsInstance<UserStatsUpdate.Loaded>()
                            .map { it.stats.fartsLogged == 0 }
                            .onStart { emit(false) }
                    }
                }
                .collect {
                    hasNoFarts = it
                    showNext()
                }
        }
    }

    override fun onAction(action: FirstMapAction) {
        when (action) {
            is FirstMapAction.SettledChanged -> {
                isSettled = action.isSettled
                if (isSettled) showNext() else closeHint()
            }
            FirstMapAction.CameraRested -> {
                isMapThere = true
                isSettled = false // the map has to rest again; the next SettledChanged says when
                closeHint()
            }
            FirstMapAction.Touched -> closeHint()
            is FirstMapAction.FartOpenChanged -> onFartOpen(action.isOpen)
            FirstMapAction.LogOpened -> endHint()
            FirstMapAction.Logged -> hasLookedAround = true
            FirstMapAction.StarterOffered -> waitsForNextTime = true
            is FirstMapAction.ForegroundChanged -> onForeground(action.isInFront)
            is FirstMapAction.AnswerStats -> answer(action.granted)
        }
        updateDue()
    }

    private fun updateDue() {
        val isDue = isUndecided && !isAnswered && !waitsForNextTime && (hasLookedAround || isNextTime)
        if (isDue != state.value.isStatsDue) setState { copy(isStatsDue = isDue) }
    }

    /** Never right after a touch or something opening: those wait until the map has settled again. */
    private fun showNext() {
        updateDue()
        val current = state.value
        if (!isSettled || current.showsHint || current.asksForStats) return
        when {
            isHintDue && hasNoFarts && isMapThere -> {
                endHint()
                setState { copy(showsHint = true, isHintSession = true) }
            }
            state.value.isStatsDue -> setState { copy(asksForStats = true) }
        }
    }

    private fun onFartOpen(isOpen: Boolean) {
        if (isOpen) endHint()
        if (isFartOpen && !isOpen) hasLookedAround = true
        isFartOpen = isOpen
    }

    private fun closeHint() {
        if (state.value.showsHint) setState { copy(showsHint = false) }
    }

    /** Never again on this install. A failed write is logged by the repository; this process remembers. */
    private fun endHint() {
        closeHint()
        if (!isHintDue) return
        isHintDue = false
        viewModelScope.launch { preferences.setMapHintShown() }
    }

    private fun onForeground(isInFront: Boolean) {
        val now = clock.now()
        val left = leftAt
        leftAt = if (isInFront) null else now
        if (isInFront && left != null && now - left >= AWAY) {
            isNextTime = true
            waitsForNextTime = false
            showNext()
        }
    }

    private fun answer(granted: Boolean) {
        if (!state.value.asksForStats) return
        isAnswered = true
        setState { copy(asksForStats = false) }
        viewModelScope.launch {
            val result = preferences.setTelemetryConsent(granted)
            if (result is AppResult.Failure) sendEvent(FirstMapEvent.SaveFailed(result.error))
        }
    }

    companion object {
        /** Being away this long makes a return "next time". */
        val AWAY = 30.minutes
    }
}
