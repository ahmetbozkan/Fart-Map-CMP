package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticStore
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAds
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.DefaultsRemoteConfig
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The catalog, the fakes and the sheet every unlock sheet test uses. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
abstract class UnlockSheetTestBase {
    protected val dispatcher = StandardTestDispatcher()
    protected val nowMs = Instant.parse("2026-12-24T18:00:00Z").toEpochMilliseconds()
    protected val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }
    protected val sessions = InMemorySessionRepository(active(SessionState.Kind.LINKED))
    protected val network = FakeNetworkStatus()
    protected val tracked = mutableListOf<AnalyticsEvent>()

    protected val king = CosmeticItem(
        "avatar_king",
        CosmeticType.AVATAR,
        "King",
        isFree = false,
        isActive = true,
        sortOrder = 1,
        description = "Long may he reign.",
        rewardedUnlockable = true,
    )
    protected val tuba = CosmeticItem(
        "sound_tuba",
        CosmeticType.SOUND,
        "Tuba",
        isFree = false,
        isActive = true,
        sortOrder = 2,
        description = "Brass section, one member.",
        rewardedUnlockable = true,
    )
    protected val freeAvatar = CosmeticItem("avatar_free", CosmeticType.AVATAR, "Bean", true, true, 0)
    protected val retired = CosmeticItem("avatar_old", CosmeticType.AVATAR, "Old", false, false, 3)
    protected val royal =
        CosmeticPack("pack_royal", "Royal Court", "Crowns.", listOf("avatar_king", "sound_tuba"), 1, true)

    protected val cosmetics = FakeCosmeticRepository(
        catalog = listOf(king, tuba, freeAvatar, retired),
        packs = listOf(royal),
    )
    protected val unlocks = FakeRewardedUnlockRepository()
    protected val store = FakeCosmeticStore(
        listOf(
            StoreProduct("avatar_king", "€0,99", period = null),
            StoreProduct("sound_tuba", "€0,99", period = null),
            StoreProduct("pack_royal", "€2,99", period = null),
        ),
    )
    protected val ads = FakeRewardedAds()
    protected var offer = AllAccessOffer(AppEnvironment.DEV, LegalLinks(null, null))
    protected val underway = UnlocksUnderway(store, ads, unlocks, CoroutineScope(dispatcher))
    protected val profiles = FakeProfileRepository()
    protected val kingTarget = UnlockTarget.Item("avatar_king")

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    protected fun active(kind: SessionState.Kind) = SessionState.Active("me", kind, AgeBand.ADULT)

    protected fun viewModel(target: UnlockTarget = kingTarget, host: UnlockHost = UnlockHost.LOG) = UnlockSheetViewModel(
        target = target,
        host = host,
        sessions = sessions,
        cosmetics = cosmetics,
        unlocks = unlocks,
        store = store,
        ads = ads,
        underway = underway,
        profiles = profiles,
        config = DefaultsRemoteConfig(),
        offer = offer,
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        clock = clock,
        zone = TimeZone.UTC,
    )

    protected fun TestScope.events(vm: UnlockSheetViewModel): List<UnlockSheetEvent> {
        val events = mutableListOf<UnlockSheetEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    protected fun TestScope.passReturnDelay() =
        advanceTimeBy(UnlockSheetViewModel.UNLOCK_RETURN_DELAY.inWholeMilliseconds + 1)

    protected fun shown() = tracked.filterIsInstance<AnalyticsEvent.CosmeticSheetShown>()

    protected val UnlockSheetViewModel.step get() = state.value.step

    protected fun token(itemId: String, inHours: Int = 24, usable: Boolean = true) =
        UnlockToken("t_$itemId$inHours", itemId, nowMs + inHours.hours.inWholeMilliseconds, usable)
}
