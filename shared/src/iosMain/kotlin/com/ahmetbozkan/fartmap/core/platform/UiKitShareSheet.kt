package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.CoreGraphics.CGRectMake
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatus
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHAuthorizationStatusNotDetermined
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIViewController
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import kotlin.coroutines.resume

/**
 * The share card through `UIActivityViewController`, and Photos with add-only access (asked once, in context, with
 * `NSPhotoLibraryAddUsageDescription`). The completion handler reports the chosen activity; a cancel sends nothing.
 */
@OptIn(ExperimentalForeignApi::class)
internal class UiKitShareSheet(private val logger: Logger) : ShareSheet {

    private val chosen = MutableSharedFlow<ShareTarget>(extraBufferCapacity = 1)

    override val completions: Flow<ShareTarget> = chosen.asSharedFlow()

    override suspend fun share(png: ByteArray, text: String): AppResult<Unit> = withContext(Dispatchers.Main) {
        val image = UIImage.imageWithData(png.toNSData())
        val presenter = topViewController()
        when {
            image == null -> failure("share", "image_decode")
            presenter == null -> failure("share", "no_presenter")
            else -> {
                val controller =
                    UIActivityViewController(activityItems = listOf(image, text), applicationActivities = null)
                controller.completionWithItemsHandler = { activityType, completed, _, error ->
                    if (error != null) failure("share", "${error.domain}:${error.code}")
                    if (completed) chosen.tryEmit(ShareTarget.fromIdentifier(activityType))
                }
                // iPad shows the sheet as a popover, which needs an anchor: the middle of the presenting view.
                // popoverPresentationController is a UIViewController category property: an extension in K/N.
                controller.popoverPresentationController?.let { popover ->
                    popover.sourceView = presenter.view
                    presenter.view.bounds.useContents {
                        popover.sourceRect = CGRectMake(size.width / 2, size.height / 2, 0.0, 0.0)
                    }
                }
                presenter.presentViewController(controller, animated = true, completion = null)
                AppResult.Success(Unit)
            }
        }
    }

    override suspend fun saveToGallery(png: ByteArray): AppResult<Unit> {
        if (!isAllowed(addOnlyAccess())) {
            logger.info(feature = FEATURE, operation = "save", event = "save_permission_denied")
            return AppResult.Failure(AppError.PermissionDenied)
        }
        val data = png.toNSData()
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.sharedPhotoLibrary().performChanges(
                changeBlock = {
                    PHAssetCreationRequest.creationRequestForAsset()
                        .addResourceWithType(PHAssetResourceTypePhoto, data = data, options = null)
                },
                completionHandler = { success, error ->
                    val result = if (success) {
                        AppResult.Success(Unit)
                    } else {
                        failure("save", error?.let { "${it.domain}:${it.code}" } ?: "unknown")
                    }
                    if (continuation.isActive) continuation.resume(result)
                },
            )
        }
    }

    /** The add-only Photos status, prompting once while it's undetermined. */
    private suspend fun addOnlyAccess(): PHAuthorizationStatus {
        val current = PHPhotoLibrary.authorizationStatusForAccessLevel(PHAccessLevelAddOnly)
        if (current != PHAuthorizationStatusNotDetermined) return current
        return suspendCancellableCoroutine { continuation ->
            PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
                if (continuation.isActive) continuation.resume(status)
            }
        }
    }

    // Denied, restricted or anything unknown fails closed.
    private fun isAllowed(status: PHAuthorizationStatus): Boolean =
        status == PHAuthorizationStatusAuthorized || status == PHAuthorizationStatusLimited

    private fun topViewController(): UIViewController? {
        // UIWindowScene.keyWindow (iOS 15+) instead of scanning windows; the app targets iOS 18.
        val window = UIApplication.sharedApplication.connectedScenes
            .filterIsInstance<UIWindowScene>()
            .firstNotNullOfOrNull { it.keyWindow }
        var top = window?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        return top
    }

    private fun failure(operation: String, reason: String): AppResult.Failure {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "${operation}_failed",
            error = AppError.Unknown,
            attributes = mapOf("reason" to reason),
        )
        return AppResult.Failure(AppError.Unknown)
    }

    private companion object {
        const val FEATURE = "share"
    }
}
