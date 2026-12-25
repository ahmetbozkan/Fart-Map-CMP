package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDevice
import platform.UIKit.UIPasteboard
import kotlin.coroutines.resume

/** A `mailto:` address opened by the system, which answers whether an app took it. */
internal class UiKitContactHandoff(private val logger: Logger) : ContactHandoff {

    override val appVersion: String
        get() = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""

    override val phoneType: String
        get() = UIDevice.currentDevice.let { "${it.model}, ${it.systemName} ${it.systemVersion}" }

    override suspend fun compose(draft: EmailDraft): Boolean = withContext(Dispatchers.Main) {
        val url = NSURL.URLWithString(draft.toMailtoUri())
        val opened = url != null && suspendCancellableCoroutine { continuation ->
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any?>()) { success ->
                if (continuation.isActive) continuation.resume(success)
            }
        }
        if (!opened) {
            logger.warn(
                feature = "contact",
                operation = "compose",
                event = "compose_failed",
                attributes = mapOf("reason" to if (url == null) "no_url" else "not_opened"),
            )
        }
        opened
    }

    override fun copy(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }
}
