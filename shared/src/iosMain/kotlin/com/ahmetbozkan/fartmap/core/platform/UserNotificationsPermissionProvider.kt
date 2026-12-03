package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatus
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusNotDetermined
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

/** Local notification authorization through `UNUserNotificationCenter`; needs no APNs and no entitlement. */
internal class UserNotificationsPermissionProvider(private val logger: Logger) : NotificationPermissionProvider {

    override suspend fun status(): NotificationPermission = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            if (continuation.isActive) continuation.resume(permissionFor(status))
        }
    }

    override suspend fun request(): Boolean {
        val current = status()
        if (current != NotificationPermission.ASKABLE) return current == NotificationPermission.GRANTED
        return suspendCancellableCoroutine { continuation ->
            UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
            ) { granted, error ->
                if (error != null) warn("request_permission", "${error.domain}:${error.code}")
                if (continuation.isActive) continuation.resume(granted)
            }
        }
    }

    // Anything unknown fails closed: never nag.
    private fun permissionFor(status: UNAuthorizationStatus?): NotificationPermission = when (status) {
        UNAuthorizationStatusNotDetermined -> NotificationPermission.ASKABLE
        UNAuthorizationStatusDenied -> NotificationPermission.BLOCKED
        UNAuthorizationStatusAuthorized,
        UNAuthorizationStatusProvisional,
        UNAuthorizationStatusEphemeral,
        -> NotificationPermission.GRANTED
        else -> NotificationPermission.BLOCKED.also { warn("permission_status", "unknown_status") }
    }

    private fun warn(operation: String, reason: String) = logger.warn(
        feature = "notifications",
        operation = operation,
        event = "${operation}_failed",
        attributes = mapOf("reason" to reason),
    )
}
