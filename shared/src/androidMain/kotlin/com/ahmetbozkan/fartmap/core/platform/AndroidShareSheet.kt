package com.ahmetbozkan.fartmap.core.platform

import android.Manifest
import android.app.PendingIntent
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/**
 * The share card through the Android chooser (a FileProvider URI, read access granted to the target only) and
 * MediaStore. The chosen target comes back through [ShareTargetReceiver], so a cancelled chooser sends nothing.
 * Android 9 and older need the storage permission to save; it's asked here, in context, and only there.
 */
internal class AndroidShareSheet(
    private val context: Context,
    private val activities: CurrentActivityTracker,
    private val logger: Logger,
) : ShareSheet {

    private val chosen = MutableSharedFlow<ShareTarget>(extraBufferCapacity = 1)
    private val requestIds = AtomicInteger()

    override val completions: Flow<ShareTarget> = chosen.asSharedFlow()

    /** Called by [ShareTargetReceiver] with the chosen app's package; only the bucket leaves this class. */
    fun onTargetChosen(packageName: String?) {
        chosen.tryEmit(ShareTarget.fromIdentifier(packageName))
    }

    // Every failure is typed: a write error, a provider/manifest drift, no app to share to, or a denied launch.
    override suspend fun share(png: ByteArray, text: String): AppResult<Unit> = try {
        val file = withContext(Dispatchers.IO) { writeCard(png) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}$AUTHORITY_SUFFIX", file)
        val chooser = chooserFor(uri, text)
        withContext(Dispatchers.Main.immediate) {
            val activity = activities.activity
            if (activity != null) {
                activity.startActivity(chooser)
            } else {
                context.startActivity(chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        AppResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: IOException) {
        failure("share", AppError.Unknown, e)
    } catch (e: IllegalArgumentException) {
        failure("share", AppError.Unknown, e)
    } catch (e: ActivityNotFoundException) {
        failure("share", AppError.Unknown, e)
    } catch (e: SecurityException) {
        failure("share", AppError.Unknown, e)
    }

    private fun chooserFor(uri: Uri, text: String): Intent {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = PNG_MIME
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val callback = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ShareTargetReceiver::class.java),
            // Mutable on purpose so the system can add the chosen component; the intent is explicit and the receiver
            // isn't exported, so nobody else can receive or redirect it.
            PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
        )
        return Intent.createChooser(send, null, callback.intentSender)
    }

    override suspend fun saveToGallery(png: ByteArray): AppResult<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q && !ensureLegacyStoragePermission()) {
            logger.info(feature = FEATURE, operation = "save", event = "save_permission_denied")
            return AppResult.Failure(AppError.PermissionDenied)
        }
        return try {
            withContext(Dispatchers.IO) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) saveToMediaStore(png) else saveLegacy(png)
            }
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            failure("save", AppError.Unknown, e)
        } catch (e: SecurityException) {
            failure("save", AppError.PermissionDenied, e)
        }
    }

    // A new name per share, so an app granted an earlier card's URI can't read this one; older cards are removed.
    private fun writeCard(png: ByteArray): File {
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, "card-${System.nanoTime()}.png").apply { writeBytes(png) }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
    private fun saveToMediaStore(png: ByteArray) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, galleryFileName())
            put(MediaStore.Images.Media.MIME_TYPE, PNG_MIME)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("MediaStore insert returned null")
        var published = false
        try {
            requireStream(resolver.openOutputStream(uri)).use { it.write(png) }
            resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
            published = true
        } finally {
            // Any failure (IO or runtime) removes the half-written pending row.
            if (!published) resolver.delete(uri, null, null)
        }
    }

    private fun requireStream(stream: OutputStream?): OutputStream = stream ?: throw IOException("No output stream")

    @Suppress("DEPRECATION") // the public Pictures folder is the only way on Android 9 and older
    private fun saveLegacy(png: ByteArray) {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
        if (!dir.exists() && !dir.mkdirs()) throw IOException("Cannot create the album folder")
        val file = File(dir, galleryFileName()).apply { writeBytes(png) }
        MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf(PNG_MIME), null)
    }

    private fun galleryFileName(): String = "fart-map-${System.currentTimeMillis()}.png"

    private suspend fun ensureLegacyStoragePermission(): Boolean {
        val activity = activities.activity as? ComponentActivity
        return when {
            isStorageGranted() -> true
            activity == null -> {
                logger.warn(
                    feature = FEATURE,
                    operation = "request_permission",
                    event = "request_permission_failed",
                    attributes = mapOf("reason" to "no_activity"),
                )
                false
            }
            else -> withContext(Dispatchers.Main.immediate) { askStorage(activity) }
        }
    }

    // Every exit unregisters the launcher and removes the observer, as in AndroidNotificationPermissionProvider.
    private suspend fun askStorage(activity: ComponentActivity): Boolean = suspendCancellableCoroutine { continuation ->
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
            "share_storage_permission_${requestIds.incrementAndGet()}",
            ActivityResultContracts.RequestPermission(),
        ) { granted -> finish(granted) }
        observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_DESTROY) finish(isStorageGranted())
        }
        activity.lifecycle.addObserver(observer)
        continuation.invokeOnCancellation { ContextCompat.getMainExecutor(activity).execute { cleanUp() } }
        launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun isStorageGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED

    private fun failure(operation: String, error: AppError, throwable: Throwable): AppResult.Failure {
        logger.error(
            feature = FEATURE,
            operation = operation,
            event = "${operation}_failed",
            error = error,
            throwable = throwable
        )
        return AppResult.Failure(error)
    }

    private companion object {
        const val FEATURE = "share"
        const val PNG_MIME = "image/png"
        const val CACHE_DIR = "shared_cards"
        const val ALBUM = "Fart Map"

        /** Must match the provider's authorities in androidApp's manifest. */
        const val AUTHORITY_SUFFIX = ".shareprovider"
    }
}
