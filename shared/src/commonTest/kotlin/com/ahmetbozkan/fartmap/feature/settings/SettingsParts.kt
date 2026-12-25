package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeAccountDeleter
import com.ahmetbozkan.fartmap.core.fakes.FakeContactHandoff
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticStore
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePushDeviceRegistration
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAdProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAds
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.platform.SupportContact
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

internal class CountingWrites : AppWriteScope {
    var cancels = 0
    override fun launchWrite(op: String, key: String?, block: suspend () -> Unit) = Unit
    override fun cancelPending() {
        cancels++
    }
}

/** A guest's Settings with every address set and nothing bought. Change the parts before [viewModel]. */
@OptIn(ExperimentalTime::class)
internal class SettingsParts(dispatcher: CoroutineDispatcher) {
    val untilMs = Instant.parse("2027-03-14T12:00:00Z").toEpochMilliseconds()
    var nowMs = Instant.parse("2026-12-25T12:00:00Z").toEpochMilliseconds()
    val guest = SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
    val sessions = InMemorySessionRepository(guest)
    val prefs = FakePreferencesRepository()
    val writes = CountingWrites()
    val marker = FakeLocalResetMarker()
    var resets = 0
    var resetResult: AppResult<Unit> = AppResult.Success(Unit)
    val deleter = FakeAccountDeleter()
    val deletion = DeletionProgress()
    val network = FakeNetworkStatus()
    val pushDevices = FakePushDeviceRegistration()
    val choices = FakeNotificationChoicesRepository()
    val permission = FakeNotificationPermissionProvider()
    val cosmetics = FakeCosmeticRepository()
    val store = FakeCosmeticStore()
    val ads = FakeRewardedAdProvider()
    val contact = FakeContactHandoff()
    val tracked = mutableListOf<AnalyticsEvent>()
    var links = LegalLinks("https://example.com/terms", "https://example.com/privacy")
    var supportEmail: String? = "help@example.com"
    private val underway =
        UnlocksUnderway(store, FakeRewardedAds(), FakeRewardedUnlockRepository(), CoroutineScope(dispatcher))

    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }

    private fun signOut() = SignOut(sessions, writes, {
        resets++
        resetResult
    }, prefs, marker, LocalResetLock())

    fun deleteAccountViewModel() = DeleteAccountViewModel(
        sessions = sessions,
        deleteAccount = DeleteAccount(deleter, signOut(), deletion),
        progress = deletion,
        cosmetics = cosmetics,
        storefront = Storefront(StoreBrand.GOOGLE_PLAY, subscriptionsUrl = "https://example.com/subscriptions"),
        network = network,
        logger = Logger(sinks = emptyList()),
        clock = clock,
    )

    fun viewModel(environment: AppEnvironment = AppEnvironment.PROD): SettingsViewModel {
        return SettingsViewModel(
            sessions = sessions,
            preferences = prefs,
            signOut = signOut(),
            pushDevices = pushDevices,
            choices = choices,
            permission = permission,
            cosmetics = cosmetics,
            store = store,
            underway = underway,
            ads = ads,
            offer = AllAccessOffer(environment, links),
            support = SupportContact(supportEmail),
            contact = contact,
            analytics = AnalyticsTracker { tracked += it },
            logger = Logger(sinks = emptyList()),
            clock = clock,
            environment = environment,
            zone = TimeZone.UTC,
        )
    }
}
