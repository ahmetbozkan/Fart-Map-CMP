package com.ahmetbozkan.fartmap.core.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * `POST_NOTIFICATIONS` on Android 13+; older versions have no prompt, only the notification switch. Android can't tell
 * never-asked from blocked without an Activity, so a missing grant reads as ASKABLE (the shell asks once per install).
 */
internal class AndroidNotificationPermissionProvider(
    private val context: Context,
    private val activities: CurrentActivityTracker,
    private val logger: Logger,
) : NotificationPermissionProvider {

    private val requestIds = AtomicInteger()

    override suspend fun status(): NotificationPermission = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            if (isGranted()) NotificationPermission.GRANTED else NotificationPermission.ASKABLE
        NotificationManagerCompat.from(context).areNotificationsEnabled() -> NotificationPermission.GRANTED
        else -> NotificationPermission.BLOCKED
    }

    override suspend fun request(): Boolean {
        // Below 13 there is nothing to prompt: report the switch.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return status() == NotificationPermission.GRANTED
        val activity = activities.activity as? ComponentActivity
        return when {
            isGranted() -> true
            activity == null -> {
                logger.warn(
                    feature = "notifications",
                    operation = "request_permission",
                    event = "request_permission_failed",
                    attributes = mapOf("reason" to "no_activity"),
                )
                false
            }
            else -> withContext(Dispatchers.Main.immediate) { ask(activity) }
        }
    }

    // Every exit (a result, the Activity destroyed under the prompt, the caller cancelled) unregisters the launcher and
    // removes the observer, as in AndroidLocationProvider.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun ask(activity: ComponentActivity): Boolean = suspendCancellableCoroutine { continuation ->
        lateinit var launcher: ActivityResultLauncher<String>
        lateinit var observer: LifecycleEventObserver
        val cleanUp = {
            launcher.unregister()
            activity.lifecycle.removeObserver(observer)
        }
        val finish = { granted: Boolean ->
            cleanUp()
            if (continuation.isActive) continuation.resume(granted)
        }
        launcher = activity.activityResultRegistry.register(
            "notification_permission_${requestIds.incrementAndGet()}",
            ActivityResultContracts.RequestPermission(),
        ) { granted -> finish(granted) }
        observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) {
                logger.warn(
                    feature = "notifications",
                    operation = "request_permission",
                    event = "request_permission_failed",
                    attributes = mapOf("reason" to "activity_destroyed"),
                )
                finish(isGranted())
            }
        }
        activity.lifecycle.addObserver(observer)
        // Lifecycle changes must happen on the main thread; cancellation may arrive on any thread.
        continuation.invokeOnCancellation { ContextCompat.getMainExecutor(activity).execute { cleanUp() } }
        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // The permission only exists on 13+; callers check the version first.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun isGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
