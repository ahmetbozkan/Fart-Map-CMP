package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.draft.DraftCache
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Settings: the sound and telemetry switches, the way to Blocked people, binning the Log Fart draft, sign-out and
 * account deletion (STORY-01-07-03, same confirm → run → session ends pattern as sign-out).
 *
 * Sign-out asks first; the guest variant carries the ADR-0018 §4 warning. A confirmed sign-out first unregisters the
 * push device (it needs the session; bounded, never blocks) and then runs [SignOut], whose
 * success ends the session; the root then replaces the shell with the auth entry, so no navigation event is sent and
 * the screen stays in `signingOut` until it is gone. A failure keeps the user signed in and shows the error.
 */
@Suppress("LongParameterList") // one dependency per collaborator, plus the build environment for dev tools
class SettingsViewModel(
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val drafts: DraftCache,
    private val signOut: SignOut,
    private val deleteAccount: DeleteAccount,
    private val pushDevices: PushDeviceRegistration,
    environment: AppEnvironment = AppEnvironment.PROD,
) : StateViewModel<SettingsState, SettingsAction, SettingsEvent>(
    SettingsState(showComponentGallery = environment == AppEnvironment.DEV),
) {

    init {
        viewModelScope.launch {
            preferences.playMarkerSounds.collect { setState { copy(playMarkerSounds = it) } }
        }
        viewModelScope.launch {
            preferences.telemetryConsent.collect { setState { copy(shareTelemetry = it == TelemetryConsent.GRANTED) } }
        }
    }

    override fun onAction(action: SettingsAction) {
        if (state.value.busy) return
        when (action) {
            is SettingsAction.SetPlayMarkerSounds -> write(action.enabled != state.value.playMarkerSounds) {
                preferences.setPlayMarkerSounds(action.enabled)
            }
            is SettingsAction.SetShareTelemetry -> write(action.enabled != state.value.shareTelemetry) {
                preferences.setTelemetryConsent(action.enabled)
            }
            SettingsAction.ClearDraft -> clearDraft()
            SettingsAction.OpenBlockedPeople, SettingsAction.OpenComponentGallery -> open(action)
            SettingsAction.SignOutTapped -> askSignOut()
            SettingsAction.ConfirmSignOut -> confirmSignOut()
            SettingsAction.CancelSignOut -> setState { copy(signOutPrompt = null) }
            SettingsAction.DeleteAccountTapped ->
                if (sessions.session.value is SessionState.Active) setState { copy(deletePrompt = true) }
            SettingsAction.ConfirmDeleteAccount -> confirmDeleteAccount()
            SettingsAction.CancelDeleteAccount -> setState { copy(deletePrompt = false) }
            SettingsAction.Back -> sendEvent(SettingsEvent.Close)
        }
    }

    /** Navigation out of Settings; the component gallery only opens in dev builds. */
    private fun open(action: SettingsAction) {
        when {
            action == SettingsAction.OpenBlockedPeople -> sendEvent(SettingsEvent.OpenBlockedPeople)
            state.value.showComponentGallery -> sendEvent(SettingsEvent.OpenComponentGallery)
        }
    }

    /** The switch follows the store: a failed write reports the error and the state never moves by itself. */
    private fun write(changed: Boolean, block: suspend () -> AppResult<Unit>) {
        if (!changed) return
        viewModelScope.launch {
            val result = block()
            if (result is AppResult.Failure) sendEvent(SettingsEvent.ShowMessage(result.error))
        }
    }

    private fun clearDraft() {
        viewModelScope.launch {
            when (val result = drafts.clear()) {
                is AppResult.Success -> sendEvent(SettingsEvent.DraftCleared)
                is AppResult.Failure -> sendEvent(SettingsEvent.ShowMessage(result.error))
            }
        }
    }

    private fun askSignOut() {
        val session = sessions.session.value as? SessionState.Active ?: return
        val prompt = if (session.kind == SessionState.Kind.ANONYMOUS) SignOutPrompt.GUEST else SignOutPrompt.LINKED
        setState { copy(signOutPrompt = prompt) }
    }

    private fun confirmSignOut() {
        if (state.value.signOutPrompt == null) return
        setState { copy(signOutPrompt = null, signingOut = true) }
        viewModelScope.launch {
            withContext(NonCancellable) { pushDevices.unregister() }
            val result = signOut()
            if (result is AppResult.Failure && sessions.session.value is SessionState.Active) {
                setState { copy(signingOut = false) }
                sendEvent(SettingsEvent.ShowMessage(result.error))
            }
        }
    }

    /** Same shape as sign-out: success ends the session (the root leaves), a failure while still Active is shown. */
    private fun confirmDeleteAccount() {
        if (!state.value.deletePrompt) return
        setState { copy(deletePrompt = false, deletingAccount = true) }
        viewModelScope.launch {
            val result = deleteAccount()
            if (result is AppResult.Failure && sessions.session.value is SessionState.Active) {
                setState { copy(deletingAccount = false) }
                sendEvent(SettingsEvent.ShowMessage(result.error))
            }
        }
    }
}
