package com.ahmetbozkan.fartmap.core.platform

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.ahmetbozkan.fartmap.core.observability.Logger

/** `ACTION_SENDTO` with a `mailto:` address, which only mail apps answer. */
internal class AndroidContactHandoff(private val context: Context, private val logger: Logger) : ContactHandoff {

    override val appVersion: String
        get() = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    override val phoneType: String get() = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"

    override suspend fun compose(draft: EmailDraft): Boolean {
        val address = Uri.parse(draft.toMailtoUri())
        val intent = Intent(Intent.ACTION_SENDTO, address).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (missing: ActivityNotFoundException) {
            logger.warn(
                feature = "contact",
                operation = "compose",
                event = "compose_failed",
                attributes = mapOf("reason" to missing::class.simpleName.orEmpty()),
            )
            false
        }
    }

    override fun copy(text: String) {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(null, text))
    }
}
