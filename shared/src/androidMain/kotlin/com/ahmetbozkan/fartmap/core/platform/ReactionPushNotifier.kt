package com.ahmetbozkan.fartmap.core.platform

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger

/**
 * Posts a reaction or follow push that FCM delivered while the app is in the foreground (FCM only draws it in the
 * background), as FCM would: channel `reactions` (tag = fart id) or `follows` (tag = the server's slot), id 0, the
 * launch intent with the push data as extras, so -04's MainActivity opens it (STORY-01-08-07). Called from
 * FartMapMessagingService on FCM's worker thread.
 */
class ReactionPushNotifier internal constructor(private val context: Context, private val logger: Logger) {

    fun showForeground(
        title: String?,
        body: String?,
        data: Map<String, String>,
        channelId: String? = null,
        tag: String? = null,
    ) {
        when (val decision = ForegroundPushPayload.decide(title, body, data, channelId, tag)) {
            is ForegroundPushDecision.Drop -> logger.warn(
                feature = FEATURE,
                operation = OPERATION,
                event = "push_foreground_dropped",
                attributes = mapOf("reason" to decision.reason),
            )
            is ForegroundPushDecision.Show -> post(decision)
        }
    }

    private fun post(show: ForegroundPushDecision.Show) {
        if (!canPost()) {
            logger.info(FEATURE, OPERATION, "push_foreground_not_shown", mapOf("reason" to "disabled"))
            return
        }
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launch == null) {
            failed("no_launch_intent", AppError.Unknown)
            return
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Extras don't tell PendingIntents apart; the data keeps two farts' taps separate if their hash codes collide.
        launch.data = Uri.parse(show.extras.getValue(ForegroundPushPayload.KEY_LINK))
        show.extras.forEach { (key, value) -> launch.putExtra(key, value) }
        val tap = PendingIntent.getActivity(
            context,
            show.tag.hashCode(),
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val channel = when {
            show.follow && show.quiet -> FollowsNotificationChannel.QUIET_ID
            show.follow -> FollowsNotificationChannel.ID
            show.quiet -> ReactionsNotificationChannel.QUIET_ID
            else -> ReactionsNotificationChannel.ID
        }
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(smallIcon())
            .setContentTitle(show.title)
            .setContentText(show.body)
            .setAutoCancel(true)
            .setContentIntent(tap)
            .setOnlyAlertOnce(show.quiet)
            .setPriority(if (show.quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        // The permission can be revoked between the check and the call.
        try {
            NotificationManagerCompat.from(context).notify(show.tag, NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            failed("security", AppError.PermissionDenied)
        }
    }

    // Android 8.0 can crash System UI on an adaptive small icon; FCM falls back to the system icon there too.
    private fun smallIcon(): Int = if (Build.VERSION.SDK_INT == Build.VERSION_CODES.O) {
        android.R.drawable.sym_def_app_icon
    } else {
        context.applicationInfo.icon
    }

    // No prompt from here: asking happens in context (STORY-01-08-01). A muted channel is left to the system.
    private fun canPost(): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                )

    private fun failed(reason: String, error: AppError) = logger.warn(
        feature = FEATURE,
        operation = OPERATION,
        event = "push_foreground_failed",
        error = error,
        attributes = mapOf("reason" to reason),
    )

    private companion object {
        const val FEATURE = "push"
        const val OPERATION = "show_foreground"
        const val NOTIFICATION_ID = 0
    }
}
