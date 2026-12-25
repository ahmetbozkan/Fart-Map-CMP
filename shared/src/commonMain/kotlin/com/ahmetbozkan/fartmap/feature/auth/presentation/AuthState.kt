package com.ahmetbozkan.fartmap.feature.auth.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError

/** The ways in from the welcome page. Apple joins on iPhone in first-run chunk 6. */
enum class AuthMethod { GOOGLE, GUEST }

/**
 * The welcome page (`first-run/screens/welcome.md`). [inProgress] names the method whose request is running; while it is
 * set, every action is ignored. [problem] is why the last try failed; it stays until the next try.
 */
data class AuthState(
    val inProgress: AuthMethod? = null,
    val problem: AppError? = null,
) {
    val isWorking: Boolean get() = inProgress != null

    /** The running method keeps its full look (it shows a spinner); the others dim. */
    fun isEnabled(method: AuthMethod): Boolean = inProgress == null || inProgress == method
}

sealed interface AuthAction {
    data object ContinueWithGoogle : AuthAction

    data object ContinueWithoutAccount : AuthAction
}

sealed interface AuthEvent {
    /** The previous account was just deleted. */
    data object AccountDeleted : AuthEvent
}
