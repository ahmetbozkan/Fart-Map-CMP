package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission

/**
 * OS notification permission (ADR-0008). Asked from the shell's soft-ask after a log (ADR-0023)
 * and from the "Turn on" button in Settings. Never throws.
 */
interface NotificationPermissionProvider {
    /** The current state, without prompting. */
    suspend fun status(): NotificationPermission

    /** Shows the OS prompt if the state is ASKABLE and returns whether notifications are allowed afterwards. */
    suspend fun request(): Boolean

    /**
     * For an explicit tap: the OS prompt and its answer, or null after opening the phone's settings instead, when the
     * OS won't prompt anymore.
     */
    suspend fun requestOrOpenSettings(): Boolean?
}
