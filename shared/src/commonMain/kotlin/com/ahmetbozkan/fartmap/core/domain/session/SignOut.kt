package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Wipes the local Firestore cache (`terminate` → `clearPersistence` → re-apply settings), LocalData.md §7.
 * Callers stop listeners and pending writes first; nothing else may touch Firestore while it runs.
 */
fun interface LocalDataReset {
    suspend fun reset(): AppResult<Unit>
}

/**
 * Sign-out in the order LocalData.md §7 requires:
 * 0. mark the wipe as pending (`local_reset_pending`); if that can't be stored, stop: nothing has changed;
 * 1. end the session; if that fails, stop: the user is still signed in and keeps their data;
 * 2. cancel pending writes, so the old account's writes neither race the wipe nor surface as the next user's errors;
 * 3. wipe the cache;
 * 4. clear user-scoped preferences — always, even if the wipe failed;
 * 5. clear the pending mark only once both 3 and 4 succeeded.
 * Returns the first failure.
 *
 * The whole run is non-cancellable: the session ending moves the root to the auth entry, which cancels the screen
 * that started the sign-out, possibly before `signOut()` even resumes. A wipe that fails or is cut short by a killed
 * process leaves the pending mark set, and [RetryPendingLocalReset] finishes it before the next sign-in.
 */
class SignOut(
    private val sessions: SessionRepository,
    private val writes: AppWriteScope,
    private val localData: LocalDataReset,
    private val preferences: PreferencesRepository,
    private val resetMarker: LocalResetMarker,
    private val resetLock: LocalResetLock,
) {
    // The lock covers the whole run, from before the session ends: a retry at the auth entry waits for this wipe and
    // then finds the mark cleared, so it never wipes under a session started in between.
    suspend operator fun invoke(): AppResult<Unit> = withContext(NonCancellable) {
        resetLock.withLock { signOutAndWipe() }
    }

    private suspend fun signOutAndWipe(): AppResult<Unit> {
        val marked = resetMarker.setPending(true)
        if (marked is AppResult.Failure) return marked

        return when (val signedOut = sessions.signOut()) {
            is AppResult.Success -> wipe()
            is AppResult.Failure -> {
                // Still signed in, nothing wiped; a stale mark would only cost one harmless extra reset later, so the
                // result of this clear is deliberately not checked (the marker logs a failure).
                resetMarker.setPending(false)
                signedOut
            }
        }
    }

    private suspend fun wipe(): AppResult<Unit> {
        writes.cancelPending()
        // A throwing reset still clears the user keys before the exception goes on to the caller (the mark stays set).
        val reset = runCatching { localData.reset() }
        val cleared = preferences.clearUserScoped()
        val result = firstFailure(reset.getOrThrow(), cleared)
        // The mark goes only once both are confirmed, so a kill in between still makes the auth entry redo both.
        // A failed clear of the mark is logged by the marker; the sign-out itself succeeded.
        if (result is AppResult.Success) resetMarker.setPending(false)
        return result
    }
}

internal fun firstFailure(vararg results: AppResult<Unit>): AppResult<Unit> =
    results.firstOrNull { it is AppResult.Failure } ?: AppResult.Success(Unit)
