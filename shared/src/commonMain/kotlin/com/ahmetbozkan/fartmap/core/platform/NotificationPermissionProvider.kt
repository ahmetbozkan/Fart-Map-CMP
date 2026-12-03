package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission

/** OS notification permission (ADR-0008). Asked only from the shell's soft-ask after a log (ADR-0023). Never throws. */
interface NotificationPermissionProvider {
    /** The current state, without prompting. */
    suspend fun status(): NotificationPermission

    /** Shows the OS prompt if the state is ASKABLE and returns whether notifications are allowed afterwards. */
    suspend fun request(): Boolean
}
