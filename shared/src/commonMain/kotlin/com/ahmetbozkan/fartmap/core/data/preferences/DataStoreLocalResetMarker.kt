package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetMarker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import okio.IOException

/**
 * `local_reset_pending` in the app's DataStore file. The key is declared with the device-scoped keys in
 * [DataStorePreferencesRepository], so `clearUserScoped()` never touches it.
 */
class DataStoreLocalResetMarker(
    private val store: DataStore<Preferences>,
    private val logger: Logger,
) : LocalResetMarker {

    // A read error counts as pending: an extra reset while signed out is harmless, a skipped one leaks the old cache.
    override val pending: Flow<Boolean> = store.data
        .map { it[DataStorePreferencesRepository.LOCAL_RESET_PENDING] == true }
        .catch { failure ->
            if (failure !is IOException) throw failure
            logFailure("read_local_reset_pending", failure)
            emit(true)
        }

    override suspend fun setPending(pending: Boolean): AppResult<Unit> = try {
        store.edit { it[DataStorePreferencesRepository.LOCAL_RESET_PENDING] = pending }
        AppResult.Success(Unit)
    } catch (failure: IOException) {
        AppResult.Failure(logFailure("write_local_reset_pending", failure))
    }

    private fun logFailure(operation: String, failure: IOException): AppError {
        val error = failure.toAppError()
        logger.error(
            feature = "preferences",
            operation = operation,
            event = "preferences_failed",
            error = error,
            throwable = failure,
        )
        return error
    }
}
