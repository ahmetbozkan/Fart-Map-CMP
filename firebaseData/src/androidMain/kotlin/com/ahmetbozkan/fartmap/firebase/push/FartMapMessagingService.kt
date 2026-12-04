package com.ahmetbozkan.fartmap.firebase.push

import com.google.firebase.messaging.FirebaseMessagingService
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Declared in androidApp's manifest. Only forwards token changes; display and opening are STORY-01-08-04. */
class FartMapMessagingService : FirebaseMessagingService(), KoinComponent {
    private val source: AndroidPushTokenSource by inject()

    // The token is neither stored nor logged here; the registration re-reads it.
    override fun onNewToken(token: String) = source.onNewToken()
}
