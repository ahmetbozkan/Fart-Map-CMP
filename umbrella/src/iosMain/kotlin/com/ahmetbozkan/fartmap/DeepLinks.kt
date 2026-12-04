package com.ahmetbozkan.fartmap

import com.ahmetbozkan.fartmap.core.navigation.DeepLinkInbox
import org.koin.mp.KoinPlatformTools

/**
 * Called by the SwiftUI shell's `onOpenURL` for `fartmap://` URLs (STORY-01-08-04). Koin is started by then
 * (`AppDelegate` → [startApp]); the inbox validates the URL and the map re-checks eligibility.
 */
fun openDeepLink(url: String) {
    KoinPlatformTools.defaultContext().getOrNull()?.get<DeepLinkInbox>()?.offerUrl(url)
}
