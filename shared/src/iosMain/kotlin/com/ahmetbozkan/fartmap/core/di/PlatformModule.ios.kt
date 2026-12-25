package com.ahmetbozkan.fartmap.core.di

import com.ahmetbozkan.fartmap.core.data.preferences.DataStorePreferencesRepository
import com.ahmetbozkan.fartmap.core.platform.AudioClipPlayer
import com.ahmetbozkan.fartmap.core.platform.AvAudioClipPlayer
import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.CoreLocationProvider
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.core.platform.MapKitMapHost
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.NwPathNetworkStatus
import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.ShareSheet
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.platform.UiKitContactHandoff
import com.ahmetbozkan.fartmap.core.platform.UiKitShareSheet
import com.ahmetbozkan.fartmap.core.platform.UnavailablePurchasesClient
import com.ahmetbozkan.fartmap.core.platform.UnavailableRewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.UserNotificationsPermissionProvider
import kotlinx.cinterop.ExperimentalForeignApi
import org.koin.dsl.module
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask

// Application Support: not user-visible and, unlike Documents, not exposed through file sharing.
internal actual val platformModule = module {
    single { DataStorePreferencesRepository.createStore(appSupportPath(DataStorePreferencesRepository.FILE_NAME)) }
    single<MapHost> { MapKitMapHost(logger = get()) }
    single<LocationProvider> { CoreLocationProvider(logger = get()) }
    single<NetworkStatus> { NwPathNetworkStatus() }
    single<NotificationPermissionProvider> { UserNotificationsPermissionProvider(logger = get()) }
    single<ContactHandoff> { UiKitContactHandoff(logger = get()) }
    single<AudioClipPlayer> { AvAudioClipPlayer(logger = get()) }
    // Inert until monetization-plumbing chunk 6 brings RevenueCat and AdMob to iOS.
    single<PurchasesClient> { UnavailablePurchasesClient() }
    single<RewardedAdProvider> { UnavailableRewardedAdProvider() }
    single<ShareSheet> { UiKitShareSheet(logger = get()) }
    single { Storefront(StoreBrand.APP_STORE, subscriptionsUrl = "https://apps.apple.com/account/subscriptions") }
}

@OptIn(ExperimentalForeignApi::class)
private fun appSupportPath(fileName: String): String {
    val appSupport: NSURL? = NSFileManager.defaultManager.URLForDirectory(
        directory = NSApplicationSupportDirectory,
        inDomain = NSUserDomainMask,
        appropriateForURL = null,
        create = true,
        error = null,
    )
    val dir = requireNotNull(appSupport?.path) { "iOS Application Support directory unavailable" }
    return "$dir/$fileName"
}
