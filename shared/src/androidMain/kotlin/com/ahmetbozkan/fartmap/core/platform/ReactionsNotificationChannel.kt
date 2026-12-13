package com.ahmetbozkan.fartmap.core.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.shared.R

/**
 * The `reactions` channel that reaction pushes name and the FCM default points to (manifest), plus the low-importance
 * `reactions_quiet` channel for the silent "+N more" update within a fart's push window (fart-detail decision 13).
 * Idempotent.
 */
internal class ReactionsNotificationChannel(private val context: Context, private val logger: Logger) {
    fun ensure() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null) {
            logger.warn(feature = "push", operation = "channel", event = "notification_manager_unavailable")
            return
        }
        val name = context.getString(R.string.notification_channel_reactions_name)
        manager.createNotificationChannel(
            NotificationChannel(ID, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notification_channel_reactions_description)
            },
        )
        val quietName = context.getString(R.string.notification_channel_reactions_quiet_name)
        manager.createNotificationChannel(
            NotificationChannel(QUIET_ID, quietName, NotificationManager.IMPORTANCE_LOW).apply {
                description = context.getString(R.string.notification_channel_reactions_quiet_description)
            },
        )
    }

    companion object {
        const val ID = "reactions"
        const val QUIET_ID = "reactions_quiet"
    }
}
