package com.ahmetbozkan.fartmap.feature.auth.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.RetryPendingLocalReset
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.launch

/**
 * Navigation after success is session-driven (the root reacts to NeedsAgeBand / Active), so no navigate event.
 * Cancelling the Google sheet is silent; a failure stays in the state as a line and the same
 * buttons are the retry.
 *
 * Every sign-in first finishes an unconfirmed sign-out wipe ([RetryPendingLocalReset]); while that fails, no session
 * starts over the previous account's cache (LocalData.md §7, fail closed).
 */
class AuthViewModel(
    private val sessions: SessionRepository,
    private val retryReset: RetryPendingLocalReset,
    private val deletion: DeletionProgress,
    private val network: NetworkStatus,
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
        setState { copy(inProgress = method, problem = null) }
        viewModelScope.launch {
            val reset = retryReset()
            val result = if (reset is AppResult.Failure) reset else request()
            val problem = when {
                result !is AppResult.Failure -> null
                // Android's Google sheet can't say it was offline, it just fails.
                reset is AppResult.Success && !network.isOnline() -> AppError.NetworkUnavailable
                else -> result.error
            }
            setState { copy(inProgress = null, problem = problem) }
        }
    }
}
