package com.ahmetbozkan.fartmap.core.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.shared.R

/**
 * The `follows` channel that follow pushes name (new follower, follow request, request accepted; follow-graph
 * decision 5), plus the low-importance `follows_quiet` channel for the silent "X and N others" update within the
 * hour's window. The server names both (Backend.md §6b). Idempotent.
 */
internal class FollowsNotificationChannel(private val context: Context, private val logger: Logger) {
    fun ensure() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null) {
            logger.warn(feature = "push", operation = "channel", event = "notification_manager_unavailable")
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(
                ID,
                context.getString(R.string.notification_channel_follows_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.notification_channel_follows_description) },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                QUIET_ID,
                context.getString(R.string.notification_channel_follows_quiet_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = context.getString(R.string.notification_channel_follows_quiet_description) },
        )
    }

    companion object {
        const val ID = "follows"
        const val QUIET_ID = "follows_quiet"
    }
}
