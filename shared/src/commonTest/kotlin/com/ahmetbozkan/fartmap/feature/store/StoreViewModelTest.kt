package com.ahmetbozkan.fartmap.feature.store

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticStore
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfLabel
import com.ahmetbozkan.fartmap.feature.store.presentation.PriceTag
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreAction
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreEvent
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreViewModel
import com.ahmetbozkan.fartmap.feature.store.presentation.priceTag
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** `20-store/screens/store.md`: one visit to the Store, its prices, its connection and what it opens. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class StoreViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.LINKED, AgeBand.ADULT))
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val nowMs = 1_000_000L
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "King", false, true, 50)
    private val ninja = CosmeticItem("avatar_ninja", CosmeticType.AVATAR, "Ninja", false, true, 60)
    private val tuba = CosmeticItem("sound_tuba", CosmeticType.SOUND, "Tuba", false, true, 50)
    private val royal = CosmeticPack("pack_royal", "Royal", null, listOf("avatar_king", "sound_tuba"), 1, true)
    private val cosmetics = FakeCosmeticRepository(
        catalog = StarterCosmetics.items + king + ninja + tuba,
        packs = listOf(royal),
    )
    private val unlocks = FakeRewardedUnlockRepository()
    private val profiles = FakeProfileRepository()
    private val store = FakeCosmeticStore(
        listOf(
            StoreProduct("avatar_king", "€0,99", period = null),
            StoreProduct("all_access", "€1,99", period = PlanPeriod.MONTHLY),
        ),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val opened = mutableListOf<StoreViewModel>()

    /** Leaves the Store at the end: an open one checks the connection forever, and `runTest` waits for all work. */
    private fun storeTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            opened.forEach { it.onAction(StoreAction.Hidden) }
        }
    }

    private fun viewModel() = StoreViewModel(
        sessions = sessions,
        cosmetics = cosmetics,
        unlocks = unlocks,
        profiles = profiles,
        store = store,
        offer = AllAccessOffer(AppEnvironment.DEV, LegalLinks(null, null)),
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        clock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
        },
    )

    private fun TestScope.opened(): StoreViewModel = viewModel().also {
        opened += it
        it.onAction(StoreAction.Opened)
        it.onAction(StoreAction.Shown)
        runCurrent()
    }

    private fun TestScope.events(vm: StoreViewModel): List<StoreEvent> {
        val events = mutableListOf<StoreEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun TestScope.leave(vm: StoreViewModel) {
        vm.onAction(StoreAction.Hidden)
        vm.onAction(StoreAction.Closed)
        advanceTimeBy(StoreViewModel.CLOSE_GRACE.inWholeMilliseconds + 1)
    }

    private fun TestScope.passConnectionCheck() =
        advanceTimeBy(StoreViewModel.CONNECTION_CHECK.inWholeMilliseconds + 1)

    private val StoreViewModel.avatarIds get() = state.value.avatars.map { it.item.id }

    private fun StoreViewModel.avatar(id: String): ShelfItem = state.value.avatars.single { it.item.id == id }

    @Test
    fun listsTheShelfWithLabelsPricesAndTheWornAvatar() = storeTest {
        cosmetics.owned.value = setOf("sound_tuba")
        profiles.publicProfiles.value = mapOf("me" to PublicProfile("Me", avatarId = "avatar_free_bean"))
        unlocks.unlocks.value = RewardedUnlocks(listOf(UnlockToken("t", "avatar_ninja", nowMs + 1, isUsable = true)))
        val vm = opened()
        val state = vm.state.value

        assertFalse(state.isLoading)
        assertEquals(listOf("avatar_king", "avatar_ninja", "avatar_free_bean", "avatar_free_cloud"), vm.avatarIds)
        assertEquals(ShelfLabel.ONE_FART, vm.avatar("avatar_ninja").label)
        assertTrue(vm.avatar("avatar_free_bean").isWorn)
        assertEquals(ShelfLabel.OWNED, state.sounds.single { it.item.id == "sound_tuba" }.label)
        assertEquals(1 to ShelfLabel.LOCKED, state.packs?.single()?.let { it.ownedCount to it.label })
        assertEquals(PriceTag.Price("€0,99"), state.priceTag("avatar_king"))
        assertEquals(PriceTag.Lock, state.priceTag("all_access")) // a plan is never an item's price
    }

    @Test
    fun aRunningSubscriptionIncludesEverythingAndAnExpiredOneNothing() = storeTest {
        cosmetics.owned.value = setOf("avatar_king", "avatar_ninja", "sound_tuba")
        cosmetics.entitlements.value = Entitlements(setOf("avatar_king"), allAccessUntilMillis = nowMs + 1)
        val vm = opened()
        assertTrue(vm.state.value.hasAllAccess)
        assertEquals(ShelfLabel.OWNED, vm.avatar("avatar_king").label)
        assertEquals(ShelfLabel.INCLUDED, vm.avatar("avatar_ninja").label)

        cosmetics.owned.value = setOf("avatar_king")
        cosmetics.entitlements.value = Entitlements(setOf("avatar_king"), allAccessUntilMillis = nowMs)
        runCurrent()
        assertFalse(vm.state.value.hasAllAccess)
        assertEquals(ShelfLabel.LOCKED, vm.avatar("avatar_ninja").label)
    }

    @Test
    fun loadingUntilTheCatalogAndTheOwnedSetArriveWhilePacksMayFollow() = storeTest {
        cosmetics.catalog.value = null
        cosmetics.owned.value = null
        cosmetics.packs.value = null
        val vm = opened()
        assertTrue(vm.state.value.isLoading)

        cosmetics.catalog.value = listOf(king)
        runCurrent()
        assertTrue(vm.state.value.isLoading)

        cosmetics.owned.value = emptySet()
        runCurrent()
        assertFalse(vm.state.value.isLoading)
        assertNull(vm.state.value.packs)

        cosmetics.packs.value = listOf(royal)
        runCurrent()
        assertEquals(1, vm.state.value.packs?.size)
    }

    @Test
    fun aPurchaseKeepsItsPlaceUntilTheNextVisit() = storeTest {
        val vm = opened()
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals("avatar_king", vm.avatarIds.first())
        assertEquals(ShelfLabel.OWNED, vm.avatar("avatar_king").label)

        leave(vm)
        vm.onAction(StoreAction.Opened)
        runCurrent()
        assertEquals(listOf("avatar_ninja", "avatar_king", "avatar_free_bean", "avatar_free_cloud"), vm.avatarIds)
    }

    @Test
    fun eachVisitCountsOnceAndARotationIsNotAVisit() = storeTest {
        val vm = opened()
        cosmetics.owned.value = setOf("avatar_king")
        vm.onAction(StoreAction.Closed)
        vm.onAction(StoreAction.Opened)
        advanceTimeBy(StoreViewModel.CLOSE_GRACE.inWholeMilliseconds * 2)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.WardrobeOpened), tracked)
        assertEquals("avatar_king", vm.avatarIds.first())

        leave(vm)
        vm.onAction(StoreAction.Opened)
        assertEquals(2, tracked.size)
    }

    @Test
    fun pricesShowAsLoadingUntilTheStoreAnswers() = storeTest {
        store.productsGate = CompletableDeferred()
        val vm = opened()
        assertFalse(vm.state.value.isLoading) // the shelf doesn't wait for prices
        assertEquals(PriceTag.Loading, vm.state.value.priceTag("avatar_king"))

        store.productsGate?.complete(Unit)
        runCurrent()
        assertEquals(PriceTag.Price("€0,99"), vm.state.value.priceTag("avatar_king"))
    }

    @Test
    fun withoutAnAnswerEverythingIsLockedAndTheNextVisitAsksAgain() = storeTest {
        val products = store.products
        store.products = AppResult.Failure(AppError.StoreUnavailable)
        val vm = opened()
        assertEquals(PriceTag.Lock, vm.state.value.priceTag("avatar_king"))

        store.products = products
        leave(vm)
        vm.onAction(StoreAction.Opened)
        runCurrent()
        assertEquals(PriceTag.Price("€0,99"), vm.state.value.priceTag("avatar_king"))

        store.products = AppResult.Failure(AppError.StoreUnavailable)
        leave(vm)
        vm.onAction(StoreAction.Opened)
        runCurrent()
        assertEquals(PriceTag.Price("€0,99"), vm.state.value.priceTag("avatar_king")) // the last known one stays
    }

    @Test
    fun offlineShowsLocksAndPricesReturnWithTheConnection() = storeTest {
        network.online = false
        val vm = opened()
        assertTrue(vm.state.value.isOffline)
        assertEquals(PriceTag.Lock, vm.state.value.priceTag("avatar_king"))

        network.online = true
        passConnectionCheck()
        assertFalse(vm.state.value.isOffline)
        assertEquals(PriceTag.Price("€0,99"), vm.state.value.priceTag("avatar_king"))

        network.online = false
        passConnectionCheck()
        assertTrue(vm.state.value.isOffline)
    }

    @Test
    fun theConnectionIsOnlyWatchedOnScreenAndTheBackgroundDoesNotEndTheVisit() = storeTest {
        val vm = opened()
        vm.onAction(StoreAction.Hidden)

        network.online = false
        passConnectionCheck()
        assertFalse(vm.state.value.isOffline)

        vm.onAction(StoreAction.Shown)
        runCurrent()
        assertTrue(vm.state.value.isOffline)
        assertEquals(1, tracked.size)
    }

    @Test
    fun everyTapOpensTheSheetAndHearItPlays() = storeTest {
        val vm = opened()
        val events = events(vm)

        vm.onAction(StoreAction.Tapped(UnlockTarget.Item("avatar_king")))
        vm.onAction(StoreAction.Tapped(UnlockTarget.Item("avatar_free_bean")))
        vm.onAction(StoreAction.Tapped(UnlockTarget.Pack("pack_royal")))
        vm.onAction(StoreAction.Hear("sound_tuba"))
        runCurrent()

        assertEquals(
            listOf(
                StoreEvent.OpenSheet(UnlockTarget.Item("avatar_king")),
                StoreEvent.OpenSheet(UnlockTarget.Item("avatar_free_bean")),
                StoreEvent.OpenSheet(UnlockTarget.Pack("pack_royal")),
                StoreEvent.PlaySound("sound_tuba"),
            ),
            events,
        )
    }

    @Test
    fun leavingBeforeTheShelfIsThereOpensNothingLater() = storeTest {
        cosmetics.catalog.value = null
        val vm = opened()
        val events = events(vm)
        vm.onAction(StoreAction.OpenAt("sound_tuba"))
        vm.onAction(StoreAction.Closed)
        cosmetics.catalog.value = listOf(tuba) // arrives while the tab is already gone
        leave(vm)

        vm.onAction(StoreAction.Opened)
        runCurrent()
        assertTrue(events.isEmpty())
    }

    @Test
    fun aRotationStillOpensTheItem() = storeTest {
        cosmetics.catalog.value = null
        val vm = opened()
        val events = events(vm)
        vm.onAction(StoreAction.OpenAt("sound_tuba"))
        vm.onAction(StoreAction.Closed)
        cosmetics.catalog.value = listOf(tuba)
        runCurrent()
        assertTrue(events.isEmpty())

        vm.onAction(StoreAction.Opened)
        runCurrent()
        assertEquals(1, events.size)
    }

    @Test
    fun aSoundFromAFartOpensOnceTheShelfIsThere() = storeTest {
        cosmetics.catalog.value = null
        val vm = opened()
        val events = events(vm)
        vm.onAction(StoreAction.OpenAt("sound_tuba"))
        runCurrent()
        assertTrue(events.isEmpty())

        cosmetics.catalog.value = listOf(tuba)
        runCurrent()
        cosmetics.owned.value = setOf("sound_tuba") // a later update doesn't open it again
        runCurrent()

        assertEquals(
            listOf<StoreEvent>(StoreEvent.OpenSheet(UnlockTarget.Item("sound_tuba"), scrollTo = true)),
            events,
        )
    }
}
