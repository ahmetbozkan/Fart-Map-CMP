package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import kotlinx.coroutines.CompletableDeferred

class FakeNotificationPermissionProvider : NotificationPermissionProvider {
    /** GRANTED by default, so tests that aren't about the soft-ask never see it. */
    var status = NotificationPermission.GRANTED
    var grantOnRequest = true
    var requests = 0

    /** Set to hold `request` until the test completes it. */
    var requestGate: CompletableDeferred<Unit>? = null

    override suspend fun status(): NotificationPermission = status

    var settingsOpened = 0

    override suspend fun requestOrOpenSettings(): Boolean? = when (status) {
        NotificationPermission.GRANTED -> true
        NotificationPermission.ASKABLE -> request().also { if (it) status = NotificationPermission.GRANTED }
        NotificationPermission.BLOCKED -> {
            settingsOpened++
            null
        }
    }

    override suspend fun request(): Boolean {
        requests++
        requestGate?.await()
        return grantOnRequest
    }
}
