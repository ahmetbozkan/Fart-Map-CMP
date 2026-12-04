package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceIdStore
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import kotlinx.coroutines.flow.first
import okio.IOException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * `push_device_id` and `push_token_rotation_pending` in the app's DataStore file, both declared in
 * [DataStorePreferencesRepository]. The id is user-scoped, so `clearUserScoped()` wipes it and the next user gets a new
 * one; the rotation mark is device-scoped and survives it.
 */
class DataStorePushDeviceIdStore(
    private val store: DataStore<Preferences>,
    private val logger: Logger,
) : PushDeviceIdStore {

    override suspend fun current(): AppResult<String?> = guarded("read_push_device_id") {
        store.data.first()[DataStorePreferencesRepository.PUSH_DEVICE_ID]
    }

    @OptIn(ExperimentalUuidApi::class)
    override suspend fun getOrCreate(): String? {
        val result = guarded("create_push_device_id") {
            val key = DataStorePreferencesRepository.PUSH_DEVICE_ID
            store.edit { prefs -> if (prefs[key] == null) prefs[key] = Uuid.random().toString() }[key]
        }
        return (result as? AppResult.Success)?.value
    }

    override suspend fun isRotationPending(): Boolean {
        val result = guarded("read_push_rotation") {
            store.data.first()[DataStorePreferencesRepository.PUSH_TOKEN_ROTATION_PENDING] == true
        }
        // Failing closed would delete the token on every sync, and each new token starts another sync.
        return (result as? AppResult.Success)?.value == true
    }

    override suspend fun setRotationPending(pending: Boolean): AppResult<Unit> = guarded("write_push_rotation") {
        val key = DataStorePreferencesRepository.PUSH_TOKEN_ROTATION_PENDING
        store.edit { prefs -> if (pending) prefs[key] = true else prefs.remove(key) }
    }

    private suspend fun <T> guarded(operation: String, block: suspend () -> T): AppResult<T> = try {
        AppResult.Success(block())
    } catch (failure: IOException) {
        logger.error(
            feature = "preferences",
            operation = operation,
            event = "preferences_failed",
            error = failure.toAppError(),
            throwable = failure,
        )
        AppResult.Failure(failure.toAppError())
    }
}
