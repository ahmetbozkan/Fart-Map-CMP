package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PriceAmount
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The sheet as the one-time starter pack offer (`20-store/screens/starter-pack.md`). */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetStarterTest : UnlockSheetTestBase() {
    private val pack = UnlockTarget.Pack("pack_royal")

    private fun product(id: String, micros: Long) =
        StoreProduct(id, "€$micros", period = null, amount = PriceAmount(micros, "EUR"))

    private val priced = listOf(
        product("avatar_king", 990_000),
        product("sound_tuba", 990_000),
        product("pack_royal", 1_490_000),
    )

    private fun sell(products: List<StoreProduct>) {
        store.products = AppResult.Success(products)
    }

    private fun TestScope.open() = viewModel(pack, UnlockHost.STARTER).also { runCurrent() }

    private fun TestScope.bought(): UnlockSheetViewModel {
        val vm = open()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        val ids = setOf("avatar_king", "sound_tuba")
        cosmetics.entitlements.value = Entitlements(ids)
        cosmetics.owned.value = ids
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
        return vm
    }

    @Test
    fun itShowsTheSavingAndNoAdNorAllAccess() = runTest(dispatcher) {
        sell(priced + StoreProduct("all_access", "€1,99", PlanPeriod.MONTHLY))
        val vm = open()

        assertEquals(24, vm.state.value.savingPercent) // 24.7 %
        assertEquals(AdOption.Hidden, vm.state.value.ad)
        assertNull(vm.state.value.allAccessPrice)
        assertTrue(shown().isEmpty()) // it has events of its own
    }

    @Test
    fun withoutAmountsThereIsNoSavingButStillAPrice() = runTest(dispatcher) {
        val vm = open()

        assertNull(vm.state.value.savingPercent)
        assertEquals(BuyOption.Price("€2,99"), vm.state.value.buy)
    }

    @Test
    fun onlyThePacksOwnSoundsPlay() = runTest(dispatcher) {
        val vm = open()
        val events = events(vm)

        listOf("sound_tuba", "avatar_king", "sound_else").forEach {
            vm.onAction(UnlockSheetAction.PreviewPackSound(it))
        }
        runCurrent()

        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.PlaySound("sound_tuba")), events)
    }

    @Test
    fun boughtItStaysUntilTheAvatarIsWorn() = runTest(dispatcher) {
        val vm = bought()
        val events = events(vm)
        passReturnDelay()
        assertTrue(events.isEmpty(), "never closes by itself")

        profiles.avatarUpdateError = AppError.Unknown
        vm.onAction(UnlockSheetAction.WearIt)
        runCurrent()
        assertEquals(UnlockNote.WEAR_FAILED, vm.state.value.note)
        assertTrue(events.isEmpty())

        profiles.avatarUpdateError = null
        vm.onAction(UnlockSheetAction.WearIt)
        runCurrent()
        assertEquals(listOf("me" to "avatar_king"), profiles.avatarUpdates)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(pack)), events)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.CosmeticUsed(CosmeticType.AVATAR, AnalyticsEvent.CosmeticUse.WEAR)),
            tracked.filterIsInstance<AnalyticsEvent.CosmeticUsed>(),
        )
    }

    @Test
    fun aSheetRebuiltAfterThePurchaseStillOffersToWearIt() = runTest(dispatcher) {
        bought()
        val rebuilt = open() // a rotation
        val events = events(rebuilt)

        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), rebuilt.step)
        assertEquals("avatar_king", rebuilt.state.value.preview?.packAvatar?.id)
        assertTrue(events.isEmpty())
        rebuilt.onAction(UnlockSheetAction.WearIt)
        runCurrent()
        assertEquals(listOf("me" to "avatar_king"), profiles.avatarUpdates)
    }

    @Test
    fun aGuestLinksAndCanStillWearIt() = runTest(dispatcher) {
        sessions.set(active(SessionState.Kind.ANONYMOUS))
        val vm = bought()
        val events = events(vm)
        assertTrue(vm.state.value.isGuest)

        vm.onAction(UnlockSheetAction.LinkAccount)
        runCurrent()
        assertTrue(events.isEmpty(), "linking keeps it open")

        vm.onAction(UnlockSheetAction.WearIt)
        runCurrent()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(pack)), events)
    }

    @Test
    fun theAvatarCantBeWornBeforeItIsBought() = runTest(dispatcher) {
        val vm = open()
        vm.onAction(UnlockSheetAction.WearIt)
        runCurrent()

        assertTrue(profiles.avatarUpdates.isEmpty())
    }
}
