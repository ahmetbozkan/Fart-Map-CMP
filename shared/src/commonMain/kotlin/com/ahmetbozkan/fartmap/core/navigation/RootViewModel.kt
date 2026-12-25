package com.ahmetbozkan.fartmap.core.navigation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.launch

data class RootState(
    val session: SessionState = SessionState.Loading,
    /** This account's deletion was started, so a missing profile means it is half gone, not new. */
    val isDeleting: Boolean = false,
)

sealed interface RootAction {
    /** The app came to the foreground: the notification permission may have changed. */
    data object AppResumed : RootAction
}

sealed interface RootEvent

/**
 * Owns the session-driven root: exposes the session for the start destination and logs `app_open` once per app root
 * (this ViewModel survives configuration changes) when a session becomes active (Observability.md §11). Each resume
 * re-syncs the push device registration.
 */
class RootViewModel(
    private val sessions: SessionRepository,
    private val analytics: AnalyticsTracker,
    private val preferences: PreferencesRepository,
    private val lastCamera: LastMapCamera,
    private val pushDevices: PushDeviceRegistration,
    private val deletion: DeletionProgress,
) : StateViewModel<RootState, RootAction, RootEvent>(RootState()) {

    private var appOpenLogged = false

    init {
        viewModelScope.launch {
            sessions.session.collect { session ->
                // In memory, and close to the old user's position: the next account must not start there.
                if (session == SessionState.SignedOut) {
                    lastCamera.clear()
                    deletion.forgetUnfinished()
                }
                setState { copy(session = session, isDeleting = deletion.isStarted) }
                if (session is SessionState.Active && !appOpenLogged) {
                    appOpenLogged = true
                    val isFirstOpen = preferences.consumeFirstOpen()
                    analytics.track(AnalyticsEvent.AppOpen(session.kind.toAnalytics(), isFirstOpen))
                }
            }
        }
    }

    override fun onAction(action: RootAction) {
        when (action) {
            RootAction.AppResumed -> viewModelScope.launch { pushDevices.sync() }
        }
    }
}

private fun SessionState.Kind.toAnalytics() = when (this) {
    SessionState.Kind.ANONYMOUS -> AnalyticsEvent.SessionKind.ANONYMOUS
    SessionState.Kind.LINKED -> AnalyticsEvent.SessionKind.LINKED
}
