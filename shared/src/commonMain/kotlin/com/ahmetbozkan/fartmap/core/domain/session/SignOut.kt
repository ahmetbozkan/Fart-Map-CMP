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
 * 3. wipe the cache, and clear the pending mark only once the wipe succeeded;
 * 4. clear user-scoped preferences — always, even if the wipe failed.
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
) {
    suspend operator fun invoke(): AppResult<Unit> = withContext(NonCancellable) {
        val marked = resetMarker.setPending(true)
        if (marked is AppResult.Failure) return@withContext marked

        val signedOut = sessions.signOut()
        if (signedOut is AppResult.Failure) {
            // Still signed in, nothing wiped; a stale mark would only cost one harmless extra reset later.
            resetMarker.setPending(false)
            return@withContext signedOut
        }

        writes.cancelPending()
        // A throwing reset still clears the user keys before the exception goes on to the caller.
        val reset = runCatching { localData.reset() }
        // A failed clear of the mark is logged by the marker; the sign-out itself succeeded.
        if (reset.getOrNull() is AppResult.Success) resetMarker.setPending(false)
        val cleared = preferences.clearUserScoped()
        listOf(reset.getOrThrow(), cleared).firstOrNull { it is AppResult.Failure } ?: AppResult.Success(Unit)
    }
}
