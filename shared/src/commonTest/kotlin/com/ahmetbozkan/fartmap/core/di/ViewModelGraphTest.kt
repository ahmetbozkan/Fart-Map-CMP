package com.ahmetbozkan.fartmap.core.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.ahmetbozkan.fartmap.core.data.write.WriteErrorMapper
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.AuthorFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.FartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.feed.FeedRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountRepository
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.DeviceTokenRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.session.AccountDeleter
import com.ahmetbozkan.fartmap.core.domain.session.AccountRepository
import com.ahmetbozkan.fartmap.core.domain.session.AuthGateway
import com.ahmetbozkan.fartmap.core.domain.session.LocalDataReset
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetMarker
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.fakes.FakeAccountDeleter
import com.ahmetbozkan.fartmap.core.fakes.FakeAccountRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeAudioClipPlayer
import com.ahmetbozkan.fartmap.core.fakes.FakeAuthGateway
import com.ahmetbozkan.fartmap.core.fakes.FakeAuthorFartsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeBannedTermsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeContactHandoff
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeDeviceTokenRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFeedRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFollowRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeGoogleIdTokenProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPromptMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeOwnFartsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePublicStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePurchasesClient
import com.ahmetbozkan.fartmap.core.fakes.FakePushDeviceRegistration
import com.ahmetbozkan.fartmap.core.fakes.FakePushTokenSource
import com.ahmetbozkan.fartmap.core.fakes.FakeReactionRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRegionCountRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAdProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeShareSheet
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.navigation.MainShellViewModel
import com.ahmetbozkan.fartmap.core.navigation.RootViewModel
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.AudioClipPlayer
import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.DefaultsRemoteConfig
import com.ahmetbozkan.fartmap.core.platform.GoogleIdTokenProvider
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.ShareSheet
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.presentation.fart.FartAppealViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartAuthorViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSoundViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.ReactionsViewModel
import com.ahmetbozkan.fartmap.core.presentation.paywall.PaywallViewModel
import com.ahmetbozkan.fartmap.core.presentation.share.SharePreviewViewModel
import com.ahmetbozkan.fartmap.core.presentation.starter.StarterOfferViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockSheetViewModel
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthViewModel
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedViewModel
import com.ahmetbozkan.fartmap.feature.logfart.presentation.LogFartViewModel
import com.ahmetbozkan.fartmap.feature.map.presentation.MapViewModel
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.EditProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowTab
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsViewModel
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.koin.core.parameter.parametersOf
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

/**
 * Creates every ViewModel through the app's own Koin modules, with fakes only for Firebase, the SDKs and the platform.
 * The ViewModel tests call the constructors themselves, so a dependency nobody binds shows up only here (or as a crash
 * when the screen opens). Add each new ViewModel.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelGraphTest {
    private val koin = koinApplication(createEagerInstances = false) {
        modules(sharedModules(AppEnvironment.DEV) + fakes)
    }.koin

    @BeforeTest fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest fun tearDown() {
        koin.close()
        Dispatchers.resetMain()
    }

    @Test
    fun screensWithoutParameters() {
        koin.get<RootViewModel>()
        koin.get<AuthViewModel>()
        koin.get<AgeGateViewModel>()
        koin.get<ProfileViewModel>()
        koin.get<EditProfileViewModel>()
        koin.get<SettingsViewModel>()
        koin.get<BlockedPeopleViewModel>()
        koin.get<DeleteAccountViewModel>()
        koin.get<FartAppealViewModel>()
        koin.get<StoreViewModel>()
        koin.get<MapViewModel>()
        koin.get<FeedViewModel>()
        koin.get<FartSafetyViewModel>()
        koin.get<MainShellViewModel>()
        koin.get<StarterOfferViewModel>()
    }

    @Test
    fun theUnlockSheetAndThePaywall() {
        UnlockHost.entries.forEach { host ->
            koin.get<UnlockSheetViewModel> { parametersOf(UnlockTarget.Item("avatar_king"), host) }
            koin.get<UnlockSheetViewModel> { parametersOf(UnlockTarget.Pack("pack_royal"), host) }
            koin.get<PaywallViewModel> { parametersOf(AnalyticsEvent.PaywallSource.STORE, host) }
        }
    }

    @Test
    fun screensOpenedWithParameters() {
        koin.get<UserProfileViewModel> { parametersOf("them", AnalyticsEvent.ProfileSource.LIST, true) }
        koin.get<FollowListsViewModel> { parametersOf("", FollowTab.FOLLOWERS) }
        koin.get<ReactionsViewModel> { parametersOf("fart", true) }
        koin.get<FartSoundViewModel> { parametersOf("sound", true) }
        koin.get<FartAuthorViewModel> { parametersOf("them") }
        koin.get<LogFartViewModel> { parametersOf(AnalyticsEvent.LogEntry.FAB) }
        val fart = ShareSubject("avatar_king", 3, 0.5, description = null, loggedAtEpochMs = 0)
        koin.get<SharePreviewViewModel> { parametersOf(fart, ShareSurface.DETAIL) }
    }
}

private val fakes = module {
    single<SessionRepository> { InMemorySessionRepository() }
    single<AccountDeleter> { FakeAccountDeleter() }
    single<AccountRepository> { FakeAccountRepository() }
    single<AuthGateway> { FakeAuthGateway() }
    single<ProfileRepository> { FakeProfileRepository() }
    single<UserStatsRepository> { FakeUserStatsRepository() }
    single<PublicStatsRepository> { FakePublicStatsRepository() }
    single<MapFartRepository> { FakeMapFartRepository() }
    single<RegionCountRepository> { FakeRegionCountRepository() }
    single<FartRepository> { FakeFartRepository() }
    single<OwnFartsRepository> { FakeOwnFartsRepository() }
    single<AuthorFartsRepository> { FakeAuthorFartsRepository() }
    single<FeedRepository> { FakeFeedRepository() }
    single<ReactionRepository> { FakeReactionRepository() }
    single<CosmeticRepository> { FakeCosmeticRepository() }
    single<RewardedUnlockRepository> { FakeRewardedUnlockRepository() }
    single<SafetyRepository> { FakeSafetyRepository() }
    single<FollowRepository> { FakeFollowRepository() }
    single<PurchasesClient> { FakePurchasesClient() }
    single<RewardedAdProvider> { FakeRewardedAdProvider() }
    single<RemoteConfig> { DefaultsRemoteConfig() }
    single<AnalyticsTracker> { AnalyticsTracker { } }
    single<LocalDataReset> { LocalDataReset { AppResult.Success(Unit) } }
    single<WriteErrorMapper> { WriteErrorMapper { AppError.Timeout } }
    single<PushTokenSource> { FakePushTokenSource() }
    single<DeviceTokenRepository> { FakeDeviceTokenRepository() }
    single<NotificationChoicesRepository> { FakeNotificationChoicesRepository() }
    single<PushDeviceRegistration> { FakePushDeviceRegistration() }
    single<PreferencesRepository> { FakePreferencesRepository() }
    single<BannedTermsRepository> { FakeBannedTermsRepository() }
    single<LocalResetMarker> { FakeLocalResetMarker() }
    single<NotificationPromptMarker> { FakeNotificationPromptMarker() }
    single<NotificationPermissionProvider> { FakeNotificationPermissionProvider() }
    single<LocationProvider> { FakeLocationProvider() }
    single<ContactHandoff> { FakeContactHandoff() }
    single<NetworkStatus> { FakeNetworkStatus() }
    single<ShareSheet> { FakeShareSheet() }
    single<AudioClipPlayer> { FakeAudioClipPlayer() }
    single<GoogleIdTokenProvider> { FakeGoogleIdTokenProvider() }
    single { Storefront(StoreBrand.GOOGLE_PLAY, subscriptionsUrl = "https://example.com") }
    single<DataStore<Preferences>> { MemoryDataStore() }
}

private class MemoryDataStore : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(data.value).also { data.value = it }
}
