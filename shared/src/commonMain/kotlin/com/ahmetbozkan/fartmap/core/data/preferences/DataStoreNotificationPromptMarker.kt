package com.ahmetbozkan.fartmap.core.data.preferences

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import okio.IOException

/**
 * `notification_permission_prompted` in the app's DataStore file. The key is declared with the device-scoped keys in
 * [DataStorePreferencesRepository], so `clearUserScoped()` never touches it.
 */
class DataStoreNotificationPromptMarker(
    private val store: DataStore<Preferences>,
    private val logger: Logger,
) : NotificationPromptMarker {

    override suspend fun consume(): Boolean = try {
        var first = false
        store.edit { prefs ->
            first = prefs[DataStorePreferencesRepository.NOTIFICATION_PERMISSION_PROMPTED] != true
            prefs[DataStorePreferencesRepository.NOTIFICATION_PERMISSION_PROMPTED] = true
        }
        first
    } catch (failure: IOException) {
        logger.error(
            feature = "preferences",
            operation = "consume_notification_prompt",
            event = "preferences_failed",
            error = failure.toAppError(),
            throwable = failure,
        )
        false
    }
}
