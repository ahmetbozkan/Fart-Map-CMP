package com.ahmetbozkan.fartmap.core.platform

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.IntentCompat
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Receives the chooser's pick (`EXTRA_CHOSEN_COMPONENT`) for [AndroidShareSheet.completions]. Declared, not exported,
 * in androidApp's manifest; only the chooser's PendingIntent reaches it.
 */
class ShareTargetReceiver : BroadcastReceiver(), KoinComponent {
    private val shareSheet: ShareSheet by inject()

    override fun onReceive(context: Context, intent: Intent) {
        val component = IntentCompat.getParcelableExtra(
            intent,
            Intent.EXTRA_CHOSEN_COMPONENT,
            ComponentName::class.java
        )
        (shareSheet as? AndroidShareSheet)?.onTargetChosen(component?.packageName)
    }
}
