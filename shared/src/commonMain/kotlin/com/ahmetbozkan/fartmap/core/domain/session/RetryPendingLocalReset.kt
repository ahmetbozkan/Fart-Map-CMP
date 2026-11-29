package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * Finishes a sign-out cleanup that wasn't confirmed ([SignOut] failed to reset or to clear the user keys, or the
 * process died mid-way): wipes the cache and clears user-scoped preferences again. Run at the auth entry before every
 * sign-in: while signed out no listener touches Firestore, so a reset is safe there, and no new session may start over
 * the old account's cache or keys. A failure, including a failed clear of the mark, is returned so the caller can
 * refuse the sign-in; the next attempt simply resets again.
 *
 * Non-cancellable like [SignOut]: a wipe cut off between `terminate()` and re-applying the settings would leave
 * Firestore without its cache settings.
 */
class RetryPendingLocalReset(
    private val resetMarker: LocalResetMarker,
    private val resetLock: LocalResetLock,
    private val preferences: PreferencesRepository,
    private val localData: LocalDataReset,
) {
    /** Waits for a sign-out still wiping, then re-reads the mark under the lock, so a finished wipe isn't redone. */
    suspend operator fun invoke(): AppResult<Unit> = withContext(NonCancellable) {
        resetLock.withLock {
            if (resetMarker.pending.first()) cleanUp() else AppResult.Success(Unit)
        }
    }

    private suspend fun cleanUp(): AppResult<Unit> {
        val reset = localData.reset()
        val cleared = preferences.clearUserScoped()
        return when (val result = firstFailure(reset, cleared)) {
            is AppResult.Failure -> result
            is AppResult.Success -> resetMarker.setPending(false)
        }
    }
}
