package com.ahmetbozkan.fartmap.firebase.di

import com.ahmetbozkan.fartmap.core.data.write.WriteErrorMapper
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.fart.AuthorFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.FartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.feed.FeedRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountRepository
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsSource
import com.ahmetbozkan.fartmap.core.domain.notifications.DeviceTokenRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoicesRepository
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
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.TelemetryCollection
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.firebase.config.FirebaseRemoteConfigAdapter
import com.ahmetbozkan.fartmap.firebase.cosmetics.FirestoreCosmeticRepository
import com.ahmetbozkan.fartmap.firebase.fart.FirestoreAuthorFartsRepository
import com.ahmetbozkan.fartmap.firebase.fart.FirestoreFartRepository
import com.ahmetbozkan.fartmap.firebase.fart.FirestoreOwnFartsRepository
import com.ahmetbozkan.fartmap.firebase.feed.FirestoreFeedRepository
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreLocalDataReset
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.follow.FirestoreFollowRepository
import com.ahmetbozkan.fartmap.firebase.map.FirestoreMapFartRepository
import com.ahmetbozkan.fartmap.firebase.map.FirestoreRegionCountRepository
import com.ahmetbozkan.fartmap.firebase.moderation.FirestoreBannedTermsSource
import com.ahmetbozkan.fartmap.firebase.notifications.FirestoreDeviceTokenRepository
import com.ahmetbozkan.fartmap.firebase.notifications.FirestoreNotificationChoicesRepository
import com.ahmetbozkan.fartmap.firebase.profile.FirestoreProfileRepository
import com.ahmetbozkan.fartmap.firebase.profile.FirestorePublicStatsRepository
import com.ahmetbozkan.fartmap.firebase.profile.FirestoreUserStatsRepository
import com.ahmetbozkan.fartmap.firebase.push.pushTokenModule
import com.ahmetbozkan.fartmap.firebase.reaction.FirestoreReactionRepository
import com.ahmetbozkan.fartmap.firebase.rewards.FirestoreRewardedUnlockRepository
import com.ahmetbozkan.fartmap.firebase.rewards.SpentUnlockTokens
import com.ahmetbozkan.fartmap.firebase.safety.FirestoreSafetyRepository
import com.ahmetbozkan.fartmap.firebase.session.FirebaseAccountDeleter
import com.ahmetbozkan.fartmap.firebase.session.FirebaseAuthGateway
import com.ahmetbozkan.fartmap.firebase.session.FirestoreAccountRepository
import com.ahmetbozkan.fartmap.firebase.telemetry.CollectionSwitch
import com.ahmetbozkan.fartmap.firebase.telemetry.ConsentedLogSink
import com.ahmetbozkan.fartmap.firebase.telemetry.CrashlyticsLogSink
import com.ahmetbozkan.fartmap.firebase.telemetry.FirebaseAnalyticsTracker
import com.ahmetbozkan.fartmap.firebase.telemetry.FirebaseTelemetryCollection
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.analytics.analytics
import dev.gitlive.firebase.crashlytics.crashlytics
import dev.gitlive.firebase.remoteconfig.remoteConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.Module
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** Firebase implementations of the `shared` contracts (ADR-0021). Composed at startup next to `sharedModules`. */
fun firebaseDataModules(): List<Module> =
    listOf(telemetryModule, configModule, firestoreModule, sessionModule, pushTokenModule)

private val sessionModule = module {
    single<AuthGateway> { FirebaseAuthGateway(get()) }
    single<AccountRepository> { FirestoreAccountRepository(get(), get(), get()) }
    single<AccountDeleter> { FirebaseAccountDeleter(get(), get()) }
    single<ProfileRepository> { FirestoreProfileRepository(get(), get(), get()) }
    single<UserStatsRepository> { FirestoreUserStatsRepository(get(), get()) }
    single<PublicStatsRepository> { FirestorePublicStatsRepository(get(), get()) }
}

private val telemetryModule = module {
    single { CollectionSwitch() }
    single(named("crashlytics")) { ConsentedLogSink(get(), CrashlyticsLogSink(Firebase.crashlytics)) } bind LogSink::class
    single<AnalyticsTracker> { FirebaseAnalyticsTracker(Firebase.analytics, get()) }
    single<TelemetryCollection> {
        FirebaseTelemetryCollection(get(), Firebase.crashlytics, Firebase.analytics, get(), get())
    }
}

private val configModule = module {
    // Eager: fetches at app start, so the levers are fresh before the first screen that reads one.
    single(createdAtStart = true) {
        FirebaseRemoteConfigAdapter(Firebase.remoteConfig, get()).also {
            it.start(CoroutineScope(SupervisorJob() + Dispatchers.Default))
        }
    } bind RemoteConfig::class
}

@OptIn(ExperimentalTime::class)
private val firestoreModule = module {
    single { FirestoreProvider() }
    single<WriteErrorMapper> { FirestoreWriteErrorMapper }
    single<LocalDataReset> { FirestoreLocalDataReset(get(), get()) }
    single<MapFartRepository> { FirestoreMapFartRepository(get(), get()) }
    single<RegionCountRepository> { FirestoreRegionCountRepository(get(), get()) }
    single<FartRepository> { FirestoreFartRepository(get(), get(), get()) }
    single<OwnFartsRepository> { FirestoreOwnFartsRepository(get(), get()) }
    single<AuthorFartsRepository> { FirestoreAuthorFartsRepository(get(), get()) }
    single<FeedRepository> { FirestoreFeedRepository(get(), get()) }
    single<ReactionRepository> { FirestoreReactionRepository(get(), get(), get()) }
    single<CosmeticRepository> { FirestoreCosmeticRepository(get(), get(), Clock.System) }
    single { SpentUnlockTokens() }
    single<RewardedUnlockRepository> { FirestoreRewardedUnlockRepository(get(), get(), get(), Clock.System) }
    single<SafetyRepository> { FirestoreSafetyRepository(get(), get(), get()) }
    single<FollowRepository> { FirestoreFollowRepository(get(), get(), get()) }
    single<DeviceTokenRepository> { FirestoreDeviceTokenRepository(get(), get()) }
    single<NotificationChoicesRepository> { FirestoreNotificationChoicesRepository(get(), get(), get()) }
    single<BannedTermsSource> { FirestoreBannedTermsSource(get(), get()) }
}
