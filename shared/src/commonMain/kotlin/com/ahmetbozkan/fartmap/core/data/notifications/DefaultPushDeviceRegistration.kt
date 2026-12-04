package com.ahmetbozkan.fartmap.core.data.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.DeviceTokenRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceIdStore
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Keeps `users/{uid}/devices/{deviceId}` in step with the session, the notification permission and the push token
 * (STORY-01-08-02). Every trigger runs the same [sync] under one lock; the last result stops repeat writes within a
 * process. The token, uid and device id are never logged.
 */
class DefaultPushDeviceRegistration(
    private val session: SessionRepository,
    private val permission: NotificationPermissionProvider,
    private val tokens: PushTokenSource,
    private val devices: DeviceTokenRepository,
    private val deviceIds: PushDeviceIdStore,
    private val logger: Logger,
) : PushDeviceRegistration {

    private sealed interface Synced {
        data class Registered(val uid: String, val token: String) : Synced
        data class Removed(val uid: String) : Synced
    }

    private val mutex = Mutex()
    private var lastSynced: Synced? = null

    /** Set by [unregister]: nothing is written for this uid until a different one becomes Active. */
    private var unregisteredUid: String? = null

    fun start(scope: CoroutineScope) {
        scope.launch {
            session.session
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .collect { uid -> if (uid != null) onActiveUid(uid) }
        }
        scope.launch { tokens.tokenChanges.collect { sync() } }
    }

    override suspend fun sync() = mutex.withLock { syncLocked() }

    private suspend fun onActiveUid(uid: String) = mutex.withLock {
        if (uid != unregisteredUid) unregisteredUid = null
        syncLocked()
    }

    private suspend fun syncLocked() {
        val uid = activeUid()
        if (!tokens.isSupported || uid == null || uid == unregisteredUid) return
        if (permission.status() == NotificationPermission.GRANTED) register(uid) else remove(uid)
    }

    private suspend fun register(uid: String) {
        val token = tokens.token()
        if (token == null) {
            logger.warn(feature = FEATURE, operation = "sync", event = "push_token_unavailable")
        } else if (lastSynced != Synced.Registered(uid, token)) {
            write(Synced.Registered(uid, token))
        }
    }

    private suspend fun write(next: Synced.Registered) {
        val id = deviceIds.getOrCreate() ?: return
        when (val result = devices.register(next.uid, id, next.token, tokens.platform)) {
            is AppResult.Success -> lastSynced = next
            is AppResult.Failure ->
                logger.warn(feature = FEATURE, operation = "sync", event = "push_register_failed", error = result.error)
        }
    }

    private suspend fun remove(uid: String) {
        if (lastSynced == Synced.Removed(uid)) return
        deviceIds.current()?.let { id ->
            val result = devices.remove(uid, id)
            if (result is AppResult.Failure) logRemoveFailure("sync", result)
        }
        lastSynced = Synced.Removed(uid)
    }

    override suspend fun unregister() = mutex.withLock {
        val uid = activeUid() ?: return@withLock
        unregisteredUid = uid
        lastSynced = null
        if (tokens.isSupported) removeBounded(uid)
    }

    /** The doc delete and the token delete run in parallel; both are given up after [UNREGISTER_TIMEOUT_MS]. */
    private suspend fun removeBounded(uid: String) {
        val id = deviceIds.current()
        val finished = withTimeoutOrNull(UNREGISTER_TIMEOUT_MS) {
            coroutineScope {
                if (id != null) {
                    launch {
                        val result = devices.removeAndWait(uid, id)
                        if (result is AppResult.Failure) logRemoveFailure("unregister", result)
                    }
                }
                launch { tokens.deleteToken() }
            }
        }
        if (finished == null) {
            logger.warn(feature = FEATURE, operation = "unregister", event = "push_unregister_timeout")
        }
    }

    private fun activeUid(): String? = (session.session.value as? SessionState.Active)?.uid

    private fun logRemoveFailure(operation: String, failure: AppResult.Failure) = logger.warn(
        feature = FEATURE,
        operation = operation,
        event = "push_device_remove_failed",
        error = failure.error,
    )

    internal companion object {
        const val UNREGISTER_TIMEOUT_MS = 3_000L
        private const val FEATURE = "push"
    }
}
