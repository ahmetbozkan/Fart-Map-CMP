package com.ahmetbozkan.fartmap.core.platform

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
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

    override suspend fun request(): Boolean = answer() == true

    /** Null when the prompt went away unanswered because its Activity was destroyed (a rotation). */
    private suspend fun answer(): Boolean? {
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

    /**
     * After two refusals Android answers "no" without a prompt. The only sign: no rationale was due before or after the
     * request. A first prompt swiped away looks the same and also leads to the settings, which is where the tap wanted
     * to go.
     */
    override suspend fun requestOrOpenSettings(): Boolean? {
        val rationaleBefore = isRationaleDue()
        val answer = answer()
        if (!wasRefusedSilently(answer, rationaleBefore, isRationaleDue())) return answer
        openSettings()
        return null
    }

    private fun isRationaleDue(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        activities.activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.POST_NOTIFICATIONS)
        } == true

    private fun openSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (missing: ActivityNotFoundException) {
            logger.warn(
                feature = "notifications",
                operation = "open_settings",
                event = "open_settings_failed",
                attributes = mapOf("reason" to missing::class.simpleName.orEmpty()),
            )
        }
    }

    // Every exit (a result, the Activity destroyed under the prompt, the caller cancelled) unregisters the launcher and
    // removes the observer, as in AndroidLocationProvider.
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun ask(activity: ComponentActivity): Boolean? = suspendCancellableCoroutine { continuation ->
        lateinit var launcher: ActivityResultLauncher<String>
        lateinit var observer: LifecycleEventObserver
        val cleanUp = {
            launcher.unregister()
            activity.lifecycle.removeObserver(observer)
        }
        val finish = { granted: Boolean? ->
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
                finish(if (isGranted()) true else null)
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

/** Android said "no" ([answer]) without showing its prompt, so only the phone's settings can still help. */
internal fun wasRefusedSilently(answer: Boolean?, rationaleBefore: Boolean, rationaleAfter: Boolean): Boolean =
    answer == false && !rationaleBefore && !rationaleAfter
