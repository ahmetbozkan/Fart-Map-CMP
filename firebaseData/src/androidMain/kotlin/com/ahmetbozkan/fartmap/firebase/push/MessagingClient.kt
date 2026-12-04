package com.ahmetbozkan.fartmap.firebase.push

import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.messaging.android
import dev.gitlive.firebase.messaging.messaging

/** Seam over FirebaseMessaging so [AndroidPushTokenSource] is host-testable. */
internal interface MessagingClient {
    var isAutoInitEnabled: Boolean
    suspend fun getToken(): String
    suspend fun deleteToken()
}

internal class FirebaseMessagingClient : MessagingClient {
    override var isAutoInitEnabled: Boolean
        get() = Firebase.messaging.android.isAutoInitEnabled
        set(value) {
            Firebase.messaging.android.isAutoInitEnabled = value
        }

    override suspend fun getToken(): String = Firebase.messaging.getToken()

    override suspend fun deleteToken() = Firebase.messaging.deleteToken()
}
