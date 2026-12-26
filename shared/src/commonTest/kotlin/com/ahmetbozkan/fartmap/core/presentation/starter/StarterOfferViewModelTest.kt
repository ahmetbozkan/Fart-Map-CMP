package com.ahmetbozkan.fartmap.core.presentation.starter

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticStore
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAds
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKey
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** When the starter pack is offered (`20-store/screens/starter-pack.md` decisions 1 and 5 to 11). */
@OptIn(ExperimentalCoroutinesApi::class)
class StarterOfferViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val packId = StarterOfferViewModel.PACK_ID
    private val nowMs = 1_766_000_000_000L
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
    }
    private val sessions = InMemorySessionRepository(active(AgeBand.ADULT))
    private val prefs = FakePreferencesRepository().apply { firstLogLineShown = true }
    private val chef = CosmeticItem("avatar_chef_chili", CosmeticType.AVATAR, "Chef Chili", false, true, 1)
    private val duck = CosmeticItem("sound_startled_duck", CosmeticType.SOUND, "Startled Duck", false, true, 2)
    private val pack = CosmeticPack(packId, "Beginner's Gas Kit", null, listOf(chef.id, duck.id), 1, true)
    private val cosmetics = FakeCosmeticRepository(catalog = listOf(chef, duck), packs = listOf(pack))
    private val store = FakeCosmeticStore(listOf(StoreProduct(packId, "$1.99", period = null)))
    private val underway =
        UnlocksUnderway(store, FakeRewardedAds(), FakeRewardedUnlockRepository(), CoroutineScope(dispatcher))
    private val network = FakeNetworkStatus()
    private var isOn = true
    private val config = object : RemoteConfig {
        @Suppress("UNCHECKED_CAST")
        override fun <T : Any> get(key: RemoteConfigKey<T>): T =
            if (key === RemoteConfigKeys.StarterPackOfferEnabled) isOn as T else key.default
    }
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun active(band: AgeBand, uid: String = "me") = SessionState.Active(uid, SessionState.Kind.LINKED, band)

    private fun viewModel() = StarterOfferViewModel(
        sessions = sessions,
        preferences = prefs,
        cosmetics = cosmetics,
        store = store,
        underway = underway,
        config = config,
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        clock = clock,
    )

    private fun StarterOfferViewModel.calm(isCalm: Boolean = true) = onAction(StarterOfferAction.CalmChanged(isCalm))

    private fun TestScope.settle() {
        advanceTimeBy(StarterOfferViewModel.SETTLE.inWholeMilliseconds + 1)
        runCurrent()
    }

    private val StarterOfferViewModel.isOpen get() = state.value.offered != null

    /** Calm for long enough: is it offered, and was the chance kept if not? */
    private fun TestScope.assertNotOffered(why: String) {
        val vm = viewModel()
        vm.calm()
        settle()
        assertFalse(vm.isOpen, why)
        assertFalse(prefs.starterOfferShown, "$why: the chance is kept")
        assertTrue(tracked.isEmpty(), why)
        vm.calm(false)
        runCurrent()
    }

    @Test
    fun itIsOfferedOnceOnACalmMap() = runTest(dispatcher) {
        val vm = viewModel()
        vm.calm()
        runCurrent()
        assertFalse(vm.isOpen, "the map has to settle first")
        settle()

        assertEquals(UnlockTarget.Pack(packId), vm.state.value.offered)
        assertTrue(prefs.starterOfferShown)

        vm.onAction(StarterOfferAction.Closed(unlocked = false))
        vm.calm(false)
        vm.calm()
        settle()
        assertFalse(vm.isOpen, "never again")
        assertEquals(
            listOf(
                AnalyticsEvent.StarterOfferShown,
                AnalyticsEvent.StarterOfferResult(AnalyticsEvent.OfferResult.DISMISSED),
            ),
            tracked,
        )
    }

    @Test
    fun itPassesTheCalmMapOnOnlyWhenThereIsNothingToOffer() = runTest(dispatcher) {
        prefs.firstLogLineShown = false
        val vm = viewModel()
        vm.calm()
        runCurrent()
        assertFalse(vm.state.value.isPassed, "the map has to settle first")
        settle()
        assertTrue(vm.state.value.isPassed)
        vm.onAction(StarterOfferAction.MapMoved)
        runCurrent()
        assertFalse(vm.state.value.isPassed)
        settle()
        assertTrue(vm.state.value.isPassed)

        prefs.firstLogLineShown = true
        sessions.set(active(AgeBand.TEEN))
        vm.calm(false)
        vm.calm()
        settle()
        assertTrue(vm.state.value.isPassed, "never for a teen")

        sessions.set(active(AgeBand.ADULT))
        vm.calm(false)
        vm.calm()
        settle()
        assertTrue(vm.isOpen)
        assertFalse(vm.state.value.isPassed)
    }

    @Test
    fun anythingOpeningOrMovingOnTheMapOnlyDelaysIt() = runTest(dispatcher) {
        val vm = viewModel()
        vm.calm()
        advanceTimeBy(900)
        vm.calm(false)
        settle()
        assertFalse(vm.isOpen)

        vm.calm()
        advanceTimeBy(900)
        vm.onAction(StarterOfferAction.MapMoved)
        advanceTimeBy(900)
        assertFalse(vm.isOpen, "the clock restarted")
        settle()
        assertTrue(vm.isOpen)
    }

    @Test
    fun aMapThatGetsBusyAsTheChanceIsSpentShowsItAtTheNextCalmMoment() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>().also { prefs.starterOfferGate = it }
        val vm = viewModel()
        vm.calm()
        settle()
        vm.calm(false)
        gate.complete(Unit)
        settle()
        assertFalse(vm.isOpen)
        assertTrue(tracked.isEmpty())

        vm.calm()
        settle()
        assertTrue(vm.isOpen)
    }

    @Test
    fun itWaitsForTheFirstLogTheSwitchAConnectionAndAPrice() = runTest(dispatcher) {
        prefs.firstLogLineShown = false
        assertNotOffered("no log yet")
        prefs.firstLogLineShown = true
        isOn = false
        assertNotOffered("switched off")
        isOn = true
        network.online = false
        assertNotOffered("offline")
        network.online = true
        store.products = AppResult.Success(emptyList())
        assertNotOffered("no price")
    }

    @Test
    fun onlyAdultsAreAsked() = runTest(dispatcher) {
        sessions.set(active(AgeBand.TEEN))
        assertNotOffered("13 to 17")
        sessions.set(active(AgeBand.UNKNOWN))
        assertNotOffered("unknown age")

        val vm = viewModel()
        vm.calm()
        settle()
        sessions.set(active(AgeBand.ADULT))
        runCurrent()
        assertTrue(vm.isOpen, "known now")
    }

    @Test
    fun neverForSubscribersOwnersOrSomeoneJustBuying() = runTest(dispatcher) {
        cosmetics.entitlements.value = null
        assertNotOffered("not known yet")
        cosmetics.entitlements.value = Entitlements()
        cosmetics.currentError = AppError.Unknown
        assertNotOffered("couldn't be read")
        cosmetics.currentError = null
        cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = nowMs + 1)
        assertNotOffered("subscriber")
        cosmetics.entitlements.value = Entitlements(setOf(duck.id))
        assertNotOffered("owns an item")
        cosmetics.entitlements.value = Entitlements()
        store.progress = MutableStateFlow(PurchaseProgress.PaymentPending)
        underway.buy("me", PurchaseTarget.Item(duck.id, CosmeticType.SOUND))
        runCurrent()
        assertNotOffered("an item is being bought")
    }

    @Test
    fun notWhileASubscriptionIsOnItsWay() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.PaymentPending)
        underway.buy("me", PurchaseTarget.AllAccess("all_access", PlanPeriod.MONTHLY))
        runCurrent()
        assertNotOffered("subscribing")
    }

    @Test
    fun aRetiredPackOrItemIsNotOffered() = runTest(dispatcher) {
        cosmetics.packs.value = listOf(pack.copy(isActive = false))
        assertNotOffered("retired pack")
        cosmetics.packs.value = listOf(pack)
        cosmetics.catalog.value = listOf(chef)
        assertNotOffered("unknown item")
    }

    @Test
    fun paidCountsAsBoughtEvenIfClosedBeforeItUnlocks() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Unlocking)
        val vm = viewModel()
        vm.calm()
        settle()
        underway.buy("me", PurchaseTarget.Pack(packId, pack.itemIds.toSet()))
        runCurrent()

        vm.onAction(StarterOfferAction.Closed(unlocked = false))

        assertEquals(AnalyticsEvent.StarterOfferResult(AnalyticsEvent.OfferResult.BOUGHT), tracked.last())
    }

    @Test
    fun aSignOutTakesItDown() = runTest(dispatcher) {
        val vm = viewModel()
        vm.calm()
        settle()
        assertTrue(vm.isOpen)

        sessions.set(SessionState.SignedOut)
        runCurrent()
        assertNull(vm.state.value.offered)
    }
}
