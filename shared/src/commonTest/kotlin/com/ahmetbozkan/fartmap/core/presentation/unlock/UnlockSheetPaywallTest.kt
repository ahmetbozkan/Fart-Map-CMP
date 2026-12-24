package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "Or get everything" and what the sheet does while and after the paywall is up (`20-store/screens/paywall.md`). */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetPaywallTest : UnlockSheetTestBase() {
    private val annual = PurchaseTarget.AllAccess("all_access:annual", PlanPeriod.ANNUAL)

    @BeforeTest
    fun sellAllAccess() {
        store.products = AppResult.Success(
            listOf(
                StoreProduct("avatar_king", "€0,99", period = null),
                StoreProduct("all_access:annual", "€14,99", PlanPeriod.ANNUAL),
                StoreProduct("all_access:monthly", "€1,99", PlanPeriod.MONTHLY),
            ),
        )
    }

    private fun TestScope.openPaywall(host: UnlockHost = UnlockHost.LOG) = viewModel(host = host).also {
        runCurrent()
        it.onAction(UnlockSheetAction.OpenPaywall)
        assertTrue(it.state.value.isPaywallOpen)
    }

    @Test
    fun theLineShowsTheMonthlyPriceInEveryHostButTheStarterOffer() = runTest(dispatcher) {
        (UnlockHost.entries - UnlockHost.STARTER).forEach { host ->
            val vm = viewModel(host = host)
            runCurrent()
            assertEquals("€1,99", vm.state.value.allAccessPrice, "$host")
        }
    }

    @Test
    fun withoutAMonthlyPriceOrInAProdBuildWithoutLegalPagesThereIsNoLine() = runTest(dispatcher) {
        offer = AllAccessOffer(AppEnvironment.PROD, LegalLinks(null, null))
        val prod = viewModel()
        runCurrent()
        assertNull(prod.state.value.allAccessPrice)
        prod.onAction(UnlockSheetAction.OpenPaywall)
        assertFalse(prod.state.value.isPaywallOpen)

        offer = AllAccessOffer(AppEnvironment.DEV, LegalLinks(null, null))
        store.products = AppResult.Success(listOf(StoreProduct("avatar_king", "€0,99", period = null)))
        val noPlan = viewModel()
        runCurrent()
        assertNull(noPlan.state.value.allAccessPrice)
    }

    @Test
    fun closingThePaywallUnchangedReturnsToTheOptions() = runTest(dispatcher) {
        val vm = openPaywall()
        vm.onAction(UnlockSheetAction.PaywallClosed)
        runCurrent()

        assertEquals(UnlockStep.Choosing, vm.step)
        assertFalse(vm.state.value.isPaywallOpen)
    }

    @Test
    fun theSheetWaitsBehindThePaywallThenUsesTheItemAtOnce() = runTest(dispatcher) {
        val vm = openPaywall()
        val events = events(vm)
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Choosing, vm.step) // the paywall is saying thanks
        assertTrue(events.isEmpty())

        vm.onAction(UnlockSheetAction.PaywallClosed)
        runCurrent()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
    }

    @Test
    fun inTheStoreTheItemIsThereToUse() = runTest(dispatcher) {
        val vm = openPaywall(UnlockHost.STORE)
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        vm.onAction(UnlockSheetAction.PaywallClosed)
        runCurrent()

        assertEquals(UnlockStep.Usable, vm.step)
    }

    @Test
    fun aSubscriptionStillOnItsWayBlocksPayingForTheItemToo() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Delayed)
        val vm = openPaywall()
        underway.buy("me", annual)
        runCurrent()
        vm.onAction(UnlockSheetAction.PaywallClosed)
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.Late(UnlockPath.BUY), vm.step)
        assertEquals(listOf<PurchaseTarget>(annual), store.bought)

        val reopened = viewModel()
        runCurrent()
        assertEquals(UnlockStep.Late(UnlockPath.BUY), reopened.step)
    }

    @Test
    fun aSubscriptionWaitingForItsPaymentKeepsTheShopOpen() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.PaymentPending)
        val vm = openPaywall()
        underway.buy("me", annual)
        runCurrent()
        vm.onAction(UnlockSheetAction.PaywallClosed)
        runCurrent()
        assertEquals(UnlockStep.Choosing, vm.step)

        val reopened = viewModel()
        runCurrent()
        assertEquals(UnlockStep.Choosing, reopened.step)
    }

    @Test
    fun aRestoreStillRunningHoldsTheSaleUntilItIsSettled() = runTest(dispatcher) {
        val vm = openPaywall()
        underway.restore("me") { }
        vm.onAction(UnlockSheetAction.PaywallClosed)
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.Restoring, vm.step)
        assertTrue(store.bought.isEmpty())

        advanceTimeBy(UnlocksUnderway.RESTORE_WAIT.inWholeMilliseconds + 1)
        assertEquals(UnlockStep.Choosing, vm.step)
        assertNull(underway.restoreOf("me"))
    }

    @Test
    fun theOtherPlanIsNeverStartedNextToARunningOne() = runTest(dispatcher) {
        store.progress = MutableStateFlow(PurchaseProgress.Unlocking)
        val first = underway.buy("me", annual)
        val second = underway.buy("me", PurchaseTarget.AllAccess("all_access:monthly", PlanPeriod.MONTHLY))
        runCurrent()

        assertTrue(first === second)
        assertEquals(listOf<PurchaseTarget>(annual), store.bought)
        assertNull(underway.subscriptionOf("someone_else"))
    }
}
