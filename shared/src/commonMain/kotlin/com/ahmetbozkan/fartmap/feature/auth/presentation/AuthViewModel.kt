package com.ahmetbozkan.fartmap.feature.auth.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.RetryPendingLocalReset
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.launch

/**
 * Navigation after success is session-driven (the root reacts to NeedsAgeBand / Active), so no navigate event.
 * Cancelling the Google sheet is silent; failures become a typed message and the user can retry.
 *
 * Every sign-in first finishes an unconfirmed sign-out wipe ([RetryPendingLocalReset]); while that fails, no session
 * starts over the previous account's cache (LocalData.md §7, fail closed).
 */
class AuthViewModel(
    private val sessions: SessionRepository,
    private val retryReset: RetryPendingLocalReset,
    private val deletion: DeletionProgress,
) : StateViewModel<AuthState, AuthAction, AuthEvent>(AuthState()) {

    init {
        // Collected, not read once: this ViewModel can be older than the session that was deleted.
        viewModelScope.launch {
            deletion.stage.collect { if (deletion.takeDone()) sendEvent(AuthEvent.AccountDeleted) }
        }
    }

    override fun onAction(action: AuthAction) {
        when (action) {
            AuthAction.ContinueWithGoogle -> run(AuthMethod.GOOGLE) { sessions.signInWithGoogle() }
            AuthAction.ContinueWithoutAccount -> run(AuthMethod.GUEST) { sessions.continueAnonymously() }
        }
    }

    private fun run(method: AuthMethod, request: suspend () -> AppResult<*>) {
        if (state.value.isWorking) return
        setState { copy(inProgress = method) }
        viewModelScope.launch {
            val reset = retryReset()
            val result = if (reset is AppResult.Failure) reset else request()
            setState { copy(inProgress = null) }
            if (result is AppResult.Failure) sendEvent(AuthEvent.ShowMessage(result.error))
        }
    }
}
