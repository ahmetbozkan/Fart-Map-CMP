package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.toAppError
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.cancellation.CancellationException

/**
 * The FCM token behind [PushTokenSource] (STORY-01-08-06). Auto-init is off in the manifest: [token] turns it on, and
 * [deleteToken] turns it off first so FCM doesn't mint a new token for nobody. Both are bounded by [TOKEN_TIMEOUT_MS].
 * The token is never logged.
 */
class AndroidPushTokenSource internal constructor(
    private val messaging: MessagingClient,
    private val logger: Logger,
) : PushTokenSource {
    override val isSupported = true
    override val platform = DevicePlatform.ANDROID

    private val changes = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val tokenChanges: Flow<Unit> = changes.asSharedFlow()

    /** From [FartMapMessagingService]; the token itself is re-read through [token]. */
    fun onNewToken() {
        changes.tryEmit(Unit)
    }

    override suspend fun token(): String? = bounded("token") {
        messaging.isAutoInitEnabled = true
        messaging.getToken().takeIf { it.isNotBlank() }
    }

    override suspend fun deleteToken(): Boolean = bounded("delete_token") {
        messaging.isAutoInitEnabled = false
        messaging.deleteToken()
        true
    } ?: false

    /** The result of [block], or null if it timed out or failed (both logged). */
    private suspend fun <T : Any> bounded(operation: String, block: suspend () -> T?): T? = try {
        var finished = false
        val result = withTimeoutOrNull(TOKEN_TIMEOUT_MS) { block().also { finished = true } }
        if (!finished) logger.warn(feature = FEATURE, operation = operation, event = "push_token_timeout")
        result
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed error below
        failure: Throwable,
    ) {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "push_token_failed",
            error = failure.toAppError(),
        )
        null
    }

    internal companion object {
        const val TOKEN_TIMEOUT_MS = 10_000L
        private const val FEATURE = "push"
    }
}
