package com.ahmetbozkan.fartmap.core.di

import com.ahmetbozkan.fartmap.core.data.consent.TelemetryConsentGate
import com.ahmetbozkan.fartmap.core.data.moderation.DefaultBannedTermsRepository
import com.ahmetbozkan.fartmap.core.data.notifications.DefaultPushDeviceRegistration
import com.ahmetbozkan.fartmap.core.data.preferences.DataStoreLocalResetMarker
import com.ahmetbozkan.fartmap.core.data.preferences.DataStoreNotificationPromptMarker
import com.ahmetbozkan.fartmap.core.data.preferences.DataStorePreferencesRepository
import com.ahmetbozkan.fartmap.core.data.preferences.DataStorePushDeviceIdStore
import com.ahmetbozkan.fartmap.core.data.profile.ProfileBootstrap
import com.ahmetbozkan.fartmap.core.data.purchases.DefaultCosmeticStore
import com.ahmetbozkan.fartmap.core.data.purchases.PurchasesSessionSync
import com.ahmetbozkan.fartmap.core.data.rewards.DefaultRewardedAds
import com.ahmetbozkan.fartmap.core.data.session.AccountProviderSync
import com.ahmetbozkan.fartmap.core.data.session.DefaultSessionRepository
import com.ahmetbozkan.fartmap.core.data.write.DefaultAppWriteScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.draft.SentLogRecovery
import com.ahmetbozkan.fartmap.core.domain.fart.ObserveVisibleMapFarts
import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPromptMarker
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceIdStore
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetMarker
import com.ahmetbozkan.fartmap.core.domain.session.RetryPendingLocalReset
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.domain.write.PendingWriteMonitor
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkInbox
import com.ahmetbozkan.fartmap.core.navigation.MainShellViewModel
import com.ahmetbozkan.fartmap.core.navigation.RootViewModel
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.ConsoleLogSink
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.Severity
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.BundledSoundPlayer
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.platform.SupportContact
import com.ahmetbozkan.fartmap.core.presentation.fart.FartAppealViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartAuthorViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSoundViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.OwnFartDeleter
import com.ahmetbozkan.fartmap.core.presentation.fart.ReactionsViewModel
import com.ahmetbozkan.fartmap.core.presentation.firstmap.FirstMapViewModel
import com.ahmetbozkan.fartmap.core.presentation.paywall.PaywallViewModel
import com.ahmetbozkan.fartmap.core.presentation.share.SharePreviewViewModel
import com.ahmetbozkan.fartmap.core.presentation.starter.StarterOfferViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockSheetViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthViewModel
import com.ahmetbozkan.fartmap.feature.feed.domain.LoadFeed
import com.ahmetbozkan.fartmap.feature.feed.presentation.FeedViewModel
import com.ahmetbozkan.fartmap.feature.logfart.data.DataStoreLogDraftRepository
import com.ahmetbozkan.fartmap.feature.logfart.domain.LogDraftRepository
import com.ahmetbozkan.fartmap.feature.logfart.presentation.LogFartViewModel
import com.ahmetbozkan.fartmap.feature.map.presentation.MapViewModel
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.EditProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowListsViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.FollowTab
import com.ahmetbozkan.fartmap.feature.profile.presentation.ProfileViewModel
import com.ahmetbozkan.fartmap.feature.profile.presentation.UserProfileViewModel
import com.ahmetbozkan.fartmap.feature.settings.domain.ObserveBlockedPeople
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsViewModel
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import org.koin.core.module.Module
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.binds
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * Everything `shared` binds (ADR-0003), including its [platformModule]. Startup composes
 * `sharedModules(env) + firebaseDataModules()`: Android in `FartMapApplication`, iOS in umbrella `startApp`.
 * The [Logger] collects every [LogSink] bound by any module (console here, Crashlytics in `firebaseData`).
 * `firebaseData` supplies the Firebase-backed contracts used here (`AuthGateway`, `AccountRepository`,
 * `ProfileRepository`, `UserStatsRepository`, `RegionCountRepository`, `WriteErrorMapper`, `LocalDataReset`, `DeviceTokenRepository`,
 * `NotificationChoicesRepository`, `PushTokenSource`, `RemoteConfig`, `RewardedUnlockRepository`).
 * `PurchasesClient` and `RewardedAdProvider` come from the Android shell's `purchasesModule` and `adsModule`
 * and, on iOS, from the platform module.
 */
fun sharedModules(environment: AppEnvironment): List<Module> =
    listOf(coreModule(environment), dataModule, featureModule, platformModule)

private fun coreModule(environment: AppEnvironment) = module {
    single { environment }
    single { AllAccessOffer(environment, LegalLinks.Published) }
    single { SupportContact.Published }
    single(named("console")) {
        val dev = environment == AppEnvironment.DEV
        ConsoleLogSink(minSeverity = if (dev) Severity.DEBUG else Severity.WARN, showThrowableMessage = dev)
    } bind LogSink::class
    single { Logger(sinks = getAll<LogSink>()) }
    single { LastMapCamera() }
    single { DeepLinkInbox(logger = get()) }
    // Main scope: the native clip player and the clip cache are touched on the main thread only.
    single<SoundPlayer> {
        BundledSoundPlayer(clips = get(), scope = CoroutineScope(SupervisorJob() + Dispatchers.Main), logger = get())
    }
}

@OptIn(ExperimentalTime::class)
private val dataModule = module {
    single<SessionRepository> {
        DefaultSessionRepository(
            auth = get(),
            accounts = get(),
            preferences = get(),
            googleTokens = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            currentYear = ::currentYear,
        )
    }
    // Eager: starts watching the session at app start (needs ProfileRepository from firebaseData; startKoin builds
    // eager singles after every module is loaded).
    single(createdAtStart = true) {
        ProfileBootstrap(session = get(), profiles = get(), logger = get()).also {
            it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
    single(createdAtStart = true) {
        AccountProviderSync(session = get(), accounts = get()).also {
            it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
    // Eager: the purchase SDK must run for the signed-in user from app start (see its KDoc).
    single(createdAtStart = true) {
        PurchasesSessionSync(session = get(), purchases = get(), logger = get()).also {
            it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
    single<CosmeticStore> {
        DefaultCosmeticStore(
            sessions = get(),
            purchases = get(),
            cosmetics = get(),
            config = get(),
            network = get(),
            analytics = get(),
            logger = get(),
            clock = Clock.System,
        )
    }
    // Main: the store and the ad SDK open their own screens from here.
    single { UnlocksUnderway(get(), get(), get(), scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)) }
    single<RewardedAds> {
        DefaultRewardedAds(
            sessions = get(),
            ads = get(),
            unlocks = get(),
            cosmetics = get(),
            config = get(),
            network = get(),
            analytics = get(),
            logger = get(),
        )
    }
    // Eager: applies the stored consent as soon as the app starts (TelemetryCollection comes from firebaseData).
    single(createdAtStart = true) {
        TelemetryConsentGate(preferences = get(), collection = get(), logger = get()).also {
            it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    }
    single<PushDeviceIdStore> { DataStorePushDeviceIdStore(store = get(), logger = get()) }
    // Eager: registers this install for push once a session is active (PushTokenSource comes from firebaseData).
    single(createdAtStart = true) {
        DefaultPushDeviceRegistration(
            session = get(),
            permission = get(),
            tokens = get(),
            devices = get(),
            deviceIds = get(),
            logger = get(),
        ).also { it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
    } bind PushDeviceRegistration::class
    single<PreferencesRepository> { DataStorePreferencesRepository(store = get(), logger = get()) }
    single<BannedTermsRepository> { DefaultBannedTermsRepository(source = get(), logger = get()) }
    single<LocalResetMarker> { DataStoreLocalResetMarker(store = get(), logger = get()) }
    single<NotificationPromptMarker> { DataStoreNotificationPromptMarker(store = get(), logger = get()) }
    single { DataStoreLogDraftRepository(store = get(), logger = get()) } binds
        arrayOf(LogDraftRepository::class, SentLogRecovery::class)
    single { DefaultAppWriteScope(logger = get(), errorMapper = get()) } binds
        arrayOf(AppWriteScope::class, PendingWriteMonitor::class)
    single { LocalResetLock() }
    factoryOf(::SignOut)
    single { DeletionProgress() }
    factoryOf(::DeleteAccount)
    factoryOf(::RetryPendingLocalReset)
}

@OptIn(ExperimentalTime::class)
private val featureModule = module {
    viewModelOf(::RootViewModel)
    viewModelOf(::AuthViewModel)
    viewModel {
        AgeGateViewModel(
            sessions = get(),
            signOut = get(),
            preferences = get(),
            links = get<AllAccessOffer>().links,
            logger = get(),
            currentYear = ::currentYear,
        )
    }
    viewModel {
        ProfileViewModel(get(), get(), get(), get(), get(), get(), get(), follows = get(), clock = Clock.System)
    }
    viewModel { (targetUid: String, source: AnalyticsEvent.ProfileSource, trackView: Boolean) ->
        UserProfileViewModel(
            targetUid = targetUid,
            source = source,
            trackView = trackView,
            sessions = get(),
            profiles = get(),
            follows = get(),
            publicStats = get(),
            authorFarts = get(),
            safety = get(),
            cosmetics = get(),
            analytics = get(),
            network = get(),
            logger = get(),
            clock = Clock.System,
        )
    }
    viewModel { (theirUid: String, tab: FollowTab) ->
        FollowListsViewModel(
            theirUid = theirUid.ifEmpty { null },
            tab = tab,
            sessions = get(),
            profiles = get(),
            follows = get(),
            analytics = get(),
            network = get(),
        )
    }
    viewModel {
        EditProfileViewModel(get(), get(), get(), get(), get(), get(), clock = Clock.System)
    }
    viewModel {
        SettingsViewModel(
            sessions = get(),
            preferences = get(),
            signOut = get(),
            pushDevices = get(),
            choices = get(),
            permission = get(),
            cosmetics = get(),
            store = get(),
            underway = get(),
            ads = get(),
            offer = get(),
            support = get(),
            contact = get(),
            analytics = get(),
            logger = get(),
            clock = Clock.System,
            environment = get(),
        )
    }
    factoryOf(::ObserveBlockedPeople)
    viewModelOf(::BlockedPeopleViewModel)
    viewModel { DeleteAccountViewModel(get(), get(), get(), get(), get(), get(), get(), clock = Clock.System) }
    viewModel { StoreViewModel(get(), get(), get(), get(), get(), get(), get(), get(), clock = Clock.System) }
    // A fresh use case per map ViewModel: it remembers the last block list across the map's re-subscriptions.
    factory { ObserveVisibleMapFarts(get(), get()) }
    factoryOf(::LoadFeed)
    viewModel {
        MapViewModel(
            get(), get(), get(), get(), get(),
            clock = Clock.System,
            regionCounts = get(),
            userStats = get(),
            profiles = get(),
            follows = get(),
        )
    }
    viewModel {
        FeedViewModel(
            load = get(), sessions = get(), location = get(), lastCamera = get(), preferences = get(),
            follows = get(), profiles = get(), safety = get(), network = get(), analytics = get(),
            clock = Clock.System,
        )
    }
    viewModelOf(::FartSafetyViewModel)
    viewModelOf(::FartAppealViewModel)
    factory { OwnFartDeleter(get(), get(), get(), get()) }
    viewModel { (fartId: String, isOwn: Boolean) -> ReactionsViewModel(fartId, isOwn, get(), get(), get(), get()) }
    viewModel { (soundId: String, isOwn: Boolean) -> FartSoundViewModel(soundId, isOwn, get(), get()) }
    viewModel { (authorUid: String) -> FartAuthorViewModel(authorUid, get()) }
    viewModel { (subject: ShareSubject, surface: ShareSurface) ->
        SharePreviewViewModel(
            subject = subject,
            surface = surface,
            sessions = get(),
            profiles = get(),
            userStats = get(),
            shareSheet = get(),
            location = get(),
            analytics = get(),
            logger = get(),
        )
    }
    viewModelOf(::MainShellViewModel)
    viewModel {
        FirstMapViewModel(sessions = get(), userStats = get(), preferences = get(), clock = Clock.System)
    }
    viewModel {
        StarterOfferViewModel(
            sessions = get(),
            preferences = get(),
            cosmetics = get(),
            store = get(),
            underway = get(),
            config = get(),
            network = get(),
            analytics = get(),
            clock = Clock.System,
        )
    }
    viewModel { (target: UnlockTarget, host: UnlockHost) ->
        UnlockSheetViewModel(
            target = target,
            host = host,
            sessions = get(),
            cosmetics = get(),
            unlocks = get(),
            store = get(),
            ads = get(),
            underway = get(),
            profiles = get(),
            config = get(),
            offer = get(),
            network = get(),
            analytics = get(),
            clock = Clock.System,
        )
    }
    viewModel { (source: AnalyticsEvent.PaywallSource, returnTo: UnlockHost) ->
        PaywallViewModel(
            source = source,
            returnTo = returnTo,
            sessions = get(),
            cosmetics = get(),
            profiles = get(),
            store = get(),
            underway = get(),
            offer = get(),
            storefront = get(),
            network = get(),
            analytics = get(),
            logger = get(),
            clock = Clock.System,
        )
    }
    viewModel { params ->
        LogFartViewModel(
            entry = params.get(),
            pick = params.getOrNull(),
            sessions = get(),
            preferences = get(),
            location = get(),
            network = get(),
            farts = get(),
            cosmetics = get(),
            unlocks = get(),
            drafts = get(),
            bannedTerms = get(),
            analytics = get(),
            logger = get(),
            clock = Clock.System,
        )
    }
}

@OptIn(ExperimentalTime::class)
private fun currentYear(): Int = Clock.System.todayIn(TimeZone.currentSystemDefault()).year
