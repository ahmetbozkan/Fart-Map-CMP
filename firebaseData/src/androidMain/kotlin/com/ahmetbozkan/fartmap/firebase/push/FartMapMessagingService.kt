package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.platform.ReactionPushNotifier
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Declared in androidApp's manifest. Forwards token changes, and foreground messages to the notifier. */
class FartMapMessagingService : FirebaseMessagingService(), KoinComponent {
    private val source: AndroidPushTokenSource by inject()
    private val notifier: ReactionPushNotifier by inject()

    // The token is neither stored nor logged here; the registration re-reads it.
    override fun onNewToken(token: String) = source.onNewToken()

    // For our notification messages this is only called in the foreground; in the background FCM draws them.
    override fun onMessageReceived(message: RemoteMessage) {
        val notification = message.notification
        notifier.showForeground(
            notification?.title,
            notification?.body,
            message.data,
            notification?.channelId,
            notification?.tag,
        )
    }
}
