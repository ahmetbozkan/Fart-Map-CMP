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
 * `push_device_id` in the app's DataStore file. The key is declared with the user-scoped keys in
 * [DataStorePreferencesRepository], so `clearUserScoped()` wipes it and the next user gets a new id.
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

    private suspend fun guarded(operation: String, block: suspend () -> String?): AppResult<String?> = try {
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
