package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import kotlinx.coroutines.flow.Flow

/** The OS push token (FCM). Inert until the platform story wires it (Android -06, iOS -05). Never throws. */
interface PushTokenSource {
    /** False where push isn't wired yet: callers then read, write and delete nothing. */
    val isSupported: Boolean
    val platform: DevicePlatform

    /** Emits when the platform reports a new token. */
    val tokenChanges: Flow<Unit>

    /** The current token, or null if it can't be had right now (logged without the token). */
    suspend fun token(): String?

    /** Invalidates the token on this install; true on success. */
    suspend fun deleteToken(): Boolean
}
