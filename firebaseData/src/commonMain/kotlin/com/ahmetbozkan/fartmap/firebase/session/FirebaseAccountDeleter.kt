package com.ahmetbozkan.fartmap.firebase.session

import com.ahmetbozkan.fartmap.core.domain.session.AccountDeleter
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.FirebaseNetworkException
import dev.gitlive.firebase.functions.functions
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * The `deleteAccount` callable behind [AccountDeleter] (STORY-01-07-03).
 *
 * Firestore's network is disabled before the request: otherwise the server's deletion reaches this device's listeners
 * first, `ProfileBootstrap` re-creates `users/{uid}` with the still-valid ID token, and the session flashes the age
 * gate. It also keeps queued writes from landing after the deletion. On success the network stays off: `SignOut`'s
 * wipe terminates this instance and the next one starts online. On any failure it is re-enabled. `DeleteAccount` runs
 * this non-cancellably, so the cancellation branch only guards other callers. `disableNetwork` isn't persisted, so a
 * killed process comes back online.
 *
 * The client timeout is above the function's 300 s, so a slow deletion isn't reported as failed while it still runs.
 */
class FirebaseAccountDeleter(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : AccountDeleter {

    override suspend fun delete(): AppResult<Unit> {
        val paused = guarded("pause_sync") { firestore.get().disableNetwork() }
        if (paused is AppResult.Failure) return paused
        val deleted = try {
            guarded("delete_account") {
                Firebase.functions(FUNCTIONS_REGION).httpsCallable(DELETE_ACCOUNT, CALL_TIMEOUT).invoke()
            }
        } catch (cancelled: CancellationException) {
            resumeSync()
            throw cancelled
        }
        if (deleted is AppResult.Failure) resumeSync()
        return deleted
    }

    /** Best effort: a failure is logged and the result ignored (a restart is online again anyway). */
    private suspend fun resumeSync() {
        withContext(NonCancellable) { guarded("resume_sync") { firestore.get().enableNetwork() } }
    }

    private suspend fun guarded(operation: String, block: suspend () -> Unit): AppResult<Unit> = try {
        block()
        AppResult.Success(Unit)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (offline: FirebaseNetworkException) {
        AppResult.Failure(logged(operation, AppError.NetworkUnavailable, offline))
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed error below
        failure: Throwable,
    ) {
        AppResult.Failure(logged(operation, failure.toAppError(), failure))
    }

    private fun logged(operation: String, error: AppError, failure: Throwable): AppError {
        logger.error(
            feature = "auth",
            operation = operation,
            event = "account_delete_failed",
            error = error,
            throwable = failure,
        )
        return error
    }

    private companion object {
        const val DELETE_ACCOUNT = "deleteAccount"
        val CALL_TIMEOUT = 330.seconds
    }
}
