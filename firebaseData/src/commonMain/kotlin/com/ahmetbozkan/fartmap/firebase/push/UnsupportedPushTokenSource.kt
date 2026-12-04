package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** The inert source used until a platform's push SDK is wired: nothing is registered. */
internal class UnsupportedPushTokenSource(override val platform: DevicePlatform) : PushTokenSource {
    override val isSupported = false
    override val tokenChanges: Flow<Unit> = emptyFlow()
    override suspend fun token(): String? = null
    override suspend fun deleteToken() = false
}
