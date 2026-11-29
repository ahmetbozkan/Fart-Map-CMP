package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.first

/**
 * Finishes a sign-out wipe that wasn't confirmed ([SignOut] failed to reset, or the process died mid-wipe). Run at the
 * auth entry before every sign-in: while signed out no listener touches Firestore, so a reset is safe there, and no
 * new session may start over the old account's cache. A failure, including a failed clear of the mark, is returned so
 * the caller can refuse the sign-in; the next attempt simply resets again.
 */
class RetryPendingLocalReset(
    private val resetMarker: LocalResetMarker,
    private val resetLock: LocalResetLock,
    private val localData: LocalDataReset,
) {
    /** Waits for a sign-out still wiping, then re-reads the mark under the lock, so a finished wipe isn't redone. */
    suspend operator fun invoke(): AppResult<Unit> = resetLock.withLock {
        if (!resetMarker.pending.first()) {
            AppResult.Success(Unit)
        } else {
            when (val reset = localData.reset()) {
                is AppResult.Failure -> reset
                is AppResult.Success -> resetMarker.setPending(false)
            }
        }
    }
}
