package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * Delete account (PRIV-03 baseline, STORY-01-07-03): the server deletes the data and the Auth user first; only once it
 * confirms does the device sign out and wipe its local data through [SignOut]. A failed request changes nothing
 * locally and is returned. A failed sign-out after a good deletion is returned too (the account is already gone).
 * [DeletionProgress] tells the rest of the app how far it came.
 *
 * Non-cancellable for the same reason as [SignOut]: the screen that started it may be torn down mid-request, and a
 * deletion the server completed must still end in a signed-out, wiped device.
 */
class DeleteAccount(
    private val deleter: AccountDeleter,
    private val signOut: SignOut,
    private val progress: DeletionProgress,
) {
    suspend operator fun invoke(): AppResult<Unit> = withContext(NonCancellable) {
        progress.start()
        when (val deleted = deleter.delete()) {
            is AppResult.Success -> {
                // First: ending the session is what brings up the screen that says goodbye.
                progress.finish()
                signOut()
            }
            is AppResult.Failure -> deleted
        }
    }
}
