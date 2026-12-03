package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
import kotlinx.coroutines.CompletableDeferred

class FakeNotificationPromptMarker : NotificationPromptMarker {
    var consumed = false
    var calls = 0

    /** Set to hold `consume` until the test completes it. */
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun consume(): Boolean {
        calls++
        gate?.await()
        return (!consumed).also { consumed = true }
    }
}
