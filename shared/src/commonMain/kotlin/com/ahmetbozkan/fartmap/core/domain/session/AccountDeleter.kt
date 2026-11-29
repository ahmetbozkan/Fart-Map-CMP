package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * Asks the server to delete the signed-in user's Fart Map data and Firebase Auth account (the `deleteAccount`
 * callable, STORY-01-07-03). Online-only, never queued; failures are logged by the implementation.
 *
 * While the request runs, local database sync is paused, so this device neither sees the server-side deletion before
 * it signs out (nothing re-creates the profile) nor sends queued writes after it. On failure sync resumes; on success
 * it stays paused until [SignOut] wipes the local data.
 */
fun interface AccountDeleter {
    suspend fun delete(): AppResult<Unit>
}
