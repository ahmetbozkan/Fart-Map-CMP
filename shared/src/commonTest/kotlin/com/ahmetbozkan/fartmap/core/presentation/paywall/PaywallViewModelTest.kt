package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PriceAmount
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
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
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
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
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** `20-store/screens/paywall.md`. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class PaywallViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val nowMs = Instant.parse("2026-12-24T12:00:00Z").toEpochMilliseconds()
    private val untilMs = Instant.parse("2027-03-14T12:00:00Z").toEpochMilliseconds()
    private val annual =
        StoreProduct("all_access:annual", "$14.99", PlanPeriod.ANNUAL, PriceAmount(14_990_000, "USD"))
    private val monthly =
        StoreProduct("all_access:monthly", "$1.99", PlanPeriod.MONTHLY, PriceAmount(1_990_000, "USD"))
    private val annualTarget = PurchaseTarget.AllAccess(annual.id, PlanPeriod.ANNUAL)
    private val sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.LINKED, AgeBand.ADULT))
    private val cosmetics = FakeCosmeticRepository()
    private val profiles = FakeProfileRepository()
    private val store = FakeCosmeticStore(listOf(monthly, annual))
    private val underway =
        UnlocksUnderway(store, FakeRewardedAds(), FakeRewardedUnlockRepository(), CoroutineScope(dispatcher))
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private var offer = AllAccessOffer(AppEnvironment.DEV, LegalLinks("https://example.com/terms", null))
    private val source = AnalyticsEvent.PaywallSource.STORE

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.opened() = PaywallViewModel(
        source = source,
        returnTo = UnlockHost.STORE,
        sessions = sessions,
        cosmetics = cosmetics,
        profiles = profiles,
        store = store,
        underway = underway,
        offer = offer,
        storefront = Storefront(StoreBrand.GOOGLE_PLAY, "https://example.com/manage"),
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(sinks = emptyList()),
        clock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(nowMs)
        },
        zone = TimeZone.UTC,
    ).also { runCurrent() }

    private fun TestScope.act(vm: PaywallViewModel, vararg actions: PaywallAction) {
        actions.forEach(vm::onAction)
        runCurrent()
    }

    private fun TestScope.serverTurnsItOn() {
        cosmetics.entitlements.value = Entitlements(setOf("a", "b"), allAccessUntilMillis = untilMs)
        runCurrent()
    }

    private val PaywallViewModel.step get() = state.value.step

    @Test
    fun opensWithAnnualSelectedAndItsSaving() = runTest(dispatcher) {
        cosmetics.entitlements.value = Entitlements(setOf("a", "b"))
        val vm = opened()

        assertEquals(PaywallStep.CHOOSING, vm.step)
        assertEquals(PlansState.Ready(listOf(annual, monthly), savingPercent = 37), vm.state.value.plans)
        assertEquals(annual, vm.state.value.selectedPlan)
        assertEquals(2, vm.state.value.boughtCount)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.PaywallShown(source)), tracked.toList())
    }

    @Test
    fun subscribingEndsInTheThankYouOnlyWhenTheServerSaysSo() = runTest(dispatcher) {
        profiles.publicProfiles.value = mapOf("me" to PublicProfile("Gary", avatarId = "avatar_king"))
        val progress = MutableStateFlow<PurchaseProgress>(PurchaseProgress.InStore)
        store.progress = progress
        val vm = opened()
        act(vm, PaywallAction.Select(PlanPeriod.MONTHLY), PaywallAction.Subscribe, PaywallAction.Subscribe)
        assertEquals(PaywallStep.IN_STORE, vm.step)
        assertEquals(listOf<PurchaseTarget>(PurchaseTarget.AllAccess(monthly.id, PlanPeriod.MONTHLY)), store.bought)

        progress.value = PurchaseProgress.Unlocked
        runCurrent()
        assertEquals(PaywallStep.UNLOCKING, vm.step)

        serverTurnsItOn()
        assertEquals(PaywallStep.SUBSCRIBED, vm.step)
        assertEquals("Gary", vm.state.value.displayName)
        act(vm, PaywallAction.Closed)
        assertTrue(tracked.none { it is AnalyticsEvent.PaywallDismissed })
    }

    @Test
    fun aSubscriberGetsTheStatusPageAndNoOfferIsCounted() = runTest(dispatcher) {
        cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = untilMs)
        val vm = opened()
        act(vm, PaywallAction.Subscribe, PaywallAction.Closed)

        assertEquals(PaywallStep.ACTIVE, vm.step)
        assertEquals(LocalDate(2027, 3, 14), vm.state.value.paidUntil)
        assertTrue(tracked.isEmpty() && store.bought.isEmpty())
    }

    @Test
    fun cancellingReturnsToThePlansAndClosingIsADismissal() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Cancelled)
        val vm = opened()
        act(vm, PaywallAction.Subscribe)
        assertEquals(PaywallStep.CHOOSING to null, vm.step to vm.state.value.note)

        act(vm, PaywallAction.Closed)
        assertEquals(
            listOf(AnalyticsEvent.PaywallShown(source), AnalyticsEvent.PaywallDismissed(source)),
            tracked.toList(),
        )
    }

    @Test
    fun aFailureThatWasChargedAfterAllStillEndsInTheThankYou() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Failed(AppError.Unknown))
        val vm = opened()
        act(vm, PaywallAction.Subscribe)
        assertEquals(PaywallStep.CHOOSING to PaywallNote.PURCHASE_FAILED, vm.step to vm.state.value.note)

        serverTurnsItOn()
        assertEquals(PaywallStep.SUBSCRIBED to null, vm.step to vm.state.value.note)
    }

    @Test
    fun aReopenedPaywallPicksUpThePurchaseAndNeverSellsAgain() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Delayed)
        underway.buy("me", annualTarget)
        val vm = opened()
        assertEquals(PaywallStep.LATE, vm.step)
        act(vm, PaywallAction.Subscribe, PaywallAction.Closed)

        assertEquals(listOf<PurchaseTarget>(annualTarget), store.bought)
        assertTrue(tracked.isEmpty())
        serverTurnsItOn()
        assertEquals(PaywallStep.SUBSCRIBED, vm.step)
    }

    @Test
    fun restoreRunsOnlyAfterTheQuestion() = runTest(dispatcher) {
        val vm = opened()
        act(vm, PaywallAction.ConfirmRestore)
        assertEquals(0, store.restores)

        act(vm, PaywallAction.Restore)
        assertEquals(RestoreQuestion.TAPPED, vm.state.value.restoreQuestion)
        act(vm, PaywallAction.DeclineRestore, PaywallAction.ConfirmRestore)
        assertEquals(0, store.restores)

        act(vm, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        assertEquals(1, store.restores)
        assertEquals(PaywallStep.RESTORING, vm.step)
        advanceTimeBy(UnlocksUnderway.RESTORE_WAIT.inWholeMilliseconds + 1)
        assertEquals(PaywallStep.CHOOSING, vm.step)
        assertEquals(PaywallNote.RESTORED_WITHOUT_ALL_ACCESS, vm.state.value.note)
    }

    @Test
    fun aRestoredSubscriptionIsAThankYouAndAFailedRestoreSaysSo() = runTest(dispatcher) {
        val vm = opened()
        store.restoreResult = AppResult.Failure(AppError.StoreUnavailable)
        act(vm, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        assertEquals(PaywallNote.RESTORE_FAILED, vm.state.value.note)

        store.restoreResult = AppResult.Success(Unit)
        act(vm, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        serverTurnsItOn()
        assertEquals(PaywallStep.SUBSCRIBED, vm.step)
    }

    @Test
    fun aServerFasterThanTheRestoreStillEndsInTheThankYou() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        store.restoreGate = gate
        val vm = opened()
        act(vm, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        serverTurnsItOn()
        gate.complete(Unit)
        runCurrent()

        assertEquals(PaywallStep.SUBSCRIBED to null, vm.step to vm.state.value.note)
    }

    @Test
    fun aRestoreOutlivesTheScreenAndAReopenedOneWaitsForIt() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        store.restoreGate = gate
        val first = opened()
        act(first, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        first.viewModelScope.cancel()

        val second = opened()
        act(second, PaywallAction.Subscribe)
        assertEquals(PaywallStep.RESTORING, second.step)
        assertTrue(store.bought.isEmpty())
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, tracked.count { it is AnalyticsEvent.PurchasesRestored })
        serverTurnsItOn()
        assertEquals(PaywallStep.SUBSCRIBED, second.step)
    }

    @Test
    fun restoringALatePurchaseReturnsToTheLateStep() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Delayed)
        val vm = opened()
        act(vm, PaywallAction.Subscribe)
        act(vm, PaywallAction.Restore, PaywallAction.ConfirmRestore)
        assertEquals(PaywallStep.UNLOCKING, vm.step)
        advanceTimeBy(UnlocksUnderway.RESTORE_WAIT.inWholeMilliseconds + 1)

        assertEquals(PaywallStep.LATE, vm.step)
    }

    @Test
    fun aGuestCanLinkAndAConflictIsExplained() = runTest(dispatcher) {
        sessions.set(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
        sessions.linkResult = AppResult.Failure(AppError.Conflict)
        val vm = opened()
        act(vm, PaywallAction.LinkAccount)
        assertEquals(PaywallNote.LINK_CONFLICT to true, vm.state.value.note to vm.state.value.isGuest)

        sessions.linkResult = AppResult.Success(LinkOutcome.LINKED)
        act(vm, PaywallAction.LinkAccount)
        assertEquals(null to false, vm.state.value.note to vm.state.value.isGuest)
    }

    @Test
    fun alreadySubscribedOnThisStoreAccountAsksToRestore() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.AlreadyOwned)
        val vm = opened()
        act(vm, PaywallAction.Subscribe)

        assertEquals(PaywallStep.CHOOSING, vm.step)
        assertEquals(RestoreQuestion.ALREADY_SUBSCRIBED, vm.state.value.restoreQuestion)
    }

    @Test
    fun onePlanIsSelectedAndNoneClosesTheTill() = runTest(dispatcher) {
        store.products = AppResult.Success(listOf(monthly))
        val one = opened()
        assertEquals(monthly, one.state.value.selectedPlan)
        act(one, PaywallAction.Select(PlanPeriod.ANNUAL))
        assertEquals(monthly, one.state.value.selectedPlan)

        store.products = AppResult.Failure(AppError.StoreUnavailable)
        val none = opened()
        act(none, PaywallAction.Subscribe)
        assertEquals(PlansState.Unavailable, none.state.value.plans)
        assertTrue(store.bought.isEmpty())
    }

    @Test
    fun prodWithoutLegalPagesSellsNothingEvenHere() = runTest(dispatcher) {
        offer = AllAccessOffer(AppEnvironment.PROD, LegalLinks("https://example.com/terms", null))
        val vm = opened()
        act(vm, PaywallAction.Subscribe)

        assertEquals(PlansState.Unavailable, vm.state.value.plans)
        assertTrue(store.bought.isEmpty())
    }

    @Test
    fun offlineLoadsThePlansOnceTheConnectionIsBack() = runTest(dispatcher) {
        network.online = false
        val vm = opened()
        assertEquals(true to PlansState.Loading, vm.state.value.isOffline to vm.state.value.plans)

        network.online = true
        advanceTimeBy(PaywallViewModel.RECONNECT_CHECK.inWholeMilliseconds + 1)
        assertEquals(annual, vm.state.value.selectedPlan)
    }

    @Test
    fun opensPagesAndSaysWhenItCant() = runTest(dispatcher) {
        val vm = opened()
        val events = mutableListOf<PaywallEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        act(
            vm,
            PaywallAction.OpenPage(PaywallPage.TERMS),
            PaywallAction.OpenPage(PaywallPage.PRIVACY), // no address: nothing opens
            PaywallAction.OpenPage(PaywallPage.SUBSCRIPTIONS),
        )
        assertEquals(
            listOf<PaywallEvent>(
                PaywallEvent.OpenUrl("https://example.com/terms"),
                PaywallEvent.OpenUrl("https://example.com/manage"),
            ),
            events,
        )
        assertNull(vm.state.value.note)
        act(vm, PaywallAction.PageNotOpened)
        assertEquals(PaywallNote.PAGE_FAILED, vm.state.value.note)
    }
}
