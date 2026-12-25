package com.ahmetbozkan.fartmap.core.di

import android.app.Application
import com.ahmetbozkan.fartmap.core.data.preferences.DataStorePreferencesRepository
import com.ahmetbozkan.fartmap.core.platform.AndroidContactHandoff
import com.ahmetbozkan.fartmap.core.platform.AndroidGoogleIdTokenProvider
import com.ahmetbozkan.fartmap.core.platform.AndroidLocationProvider
import com.ahmetbozkan.fartmap.core.platform.AndroidNetworkStatus
import com.ahmetbozkan.fartmap.core.platform.AndroidNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.AndroidShareSheet
import com.ahmetbozkan.fartmap.core.platform.AudioClipPlayer
import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.CurrentActivityTracker
import com.ahmetbozkan.fartmap.core.platform.FollowsNotificationChannel
import com.ahmetbozkan.fartmap.core.platform.GoogleIdTokenProvider
import com.ahmetbozkan.fartmap.core.platform.GoogleMapsMapHost
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.core.platform.MediaPlayerClipPlayer
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.ReactionPushNotifier
import com.ahmetbozkan.fartmap.core.platform.ReactionsNotificationChannel
import com.ahmetbozkan.fartmap.core.platform.ShareSheet
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.platform.Storefront
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

internal actual val platformModule = module {
    single {
        val file = androidContext().filesDir.resolve(DataStorePreferencesRepository.FILE_NAME)
        DataStorePreferencesRepository.createStore(file.absolutePath)
    }
    // Eager: it must be registered before the first Activity resumes, or the sheet has no Activity to attach to.
    single(createdAtStart = true) { CurrentActivityTracker(androidContext() as Application) }
    single<GoogleIdTokenProvider> {
        AndroidGoogleIdTokenProvider(context = androidContext(), activities = get(), logger = get())
    }
    single<MapHost> { GoogleMapsMapHost(logger = get()) }
    single<LocationProvider> {
        AndroidLocationProvider(context = androidContext(), activities = get(), logger = get())
    }
    single<NotificationPermissionProvider> {
        AndroidNotificationPermissionProvider(context = androidContext(), activities = get(), logger = get())
    }
    single<ContactHandoff> { AndroidContactHandoff(context = androidContext(), logger = get()) }
    // Eager: the channel must exist before a push token reaches the server.
    single(createdAtStart = true) { ReactionsNotificationChannel(androidContext(), get()).also { it.ensure() } }
    single(createdAtStart = true) { FollowsNotificationChannel(androidContext(), get()).also { it.ensure() } }
    // Injected by firebaseData's FartMapMessagingService.
    single { ReactionPushNotifier(androidContext(), get()) }
    single<NetworkStatus> { AndroidNetworkStatus(context = androidContext(), logger = get()) }
    single<AudioClipPlayer> { MediaPlayerClipPlayer(logger = get()) }
    // One instance: ShareTargetReceiver reports the chooser's pick to it.
    single<ShareSheet> { AndroidShareSheet(context = androidContext(), activities = get(), logger = get()) }
    single {
        val app = androidContext().packageName
        // `all_access` is the Play subscription both plans belong to (DataContracts §3.13).
        val page = "https://play.google.com/store/account/subscriptions?sku=all_access&package=$app"
        Storefront(StoreBrand.GOOGLE_PLAY, subscriptionsUrl = page)
    }
}
