package com.ahmetbozkan.fartmap

import android.content.Intent
import android.graphics.Color
import android.os.BadParcelableException
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkInbox
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val deepLinks: DeepLinkInbox by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Dark only (ADR-0030): light bar icons on the dark app even when the system is in light mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // A recreated activity (rotation, process restore) already handled its intent.
        if (savedInstanceState == null) offerDeepLink(intent)
        setContent { App() }
    }

    // singleTask: a push tap or a fartmap:// link while the app runs arrives here (STORY-01-08-04).
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerDeepLink(intent)
    }

    /**
     * A tapped system-drawn push carries FCM's data as extras; a `fartmap://` link arrives as VIEW data. Parsing and
     * validation live in shared (`DeepLinkInbox`). A relaunch from recents replays the old intent, so it is ignored.
     */
    private fun offerDeepLink(intent: Intent?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        try {
            val pushLink = intent.getStringExtra(EXTRA_LINK)
            when {
                pushLink != null -> deepLinks.offerPush(pushLink, intent.getStringExtra(EXTRA_NOTIFICATION_TYPE))
                intent.action == Intent.ACTION_VIEW && intent.data != null -> deepLinks.offerUrl(intent.dataString)
            }
        } catch (e: BadParcelableException) {
            // Below API 33 reading one extra unparcels them all, and another app can send a class we don't have.
            deepLinks.rejectUnreadable(e)
        }
    }

    private companion object {
        /** The reaction push's data keys (STORY-01-08-03 payload). */
        const val EXTRA_LINK = "link"
        const val EXTRA_NOTIFICATION_TYPE = "notification_type"
    }
}
