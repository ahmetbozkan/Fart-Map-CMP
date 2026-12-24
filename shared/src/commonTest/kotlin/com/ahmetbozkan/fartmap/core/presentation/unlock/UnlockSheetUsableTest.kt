package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Something the user can already use, tapped in the Store (`20-store/screens/store.md` decisions 3 and 10). */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetUsableTest : UnlockSheetTestBase() {
    private val freeTarget = UnlockTarget.Item("avatar_free")

    @Test
    fun aFreeAvatarIsWornFromTheStoreAndTheSheetStays() = runTest(dispatcher) {
        profiles.publicProfiles.value = mapOf("me" to PublicProfile("Me", avatarId = "avatar_king"))
        val vm = viewModel(freeTarget, UnlockHost.STORE)
        val events = events(vm)
        runCurrent()
        assertEquals(UnlockStep.Usable, vm.step)
        assertEquals("Bean", vm.state.value.preview?.name)
        assertFalse(vm.state.value.isWorn)

        vm.onAction(UnlockSheetAction.WearIt)
        vm.onAction(UnlockSheetAction.WearIt)
        runCurrent()

        assertEquals(listOf("me" to "avatar_free"), profiles.avatarUpdates)
        assertTrue(vm.state.value.isWorn)
        assertTrue(events.isEmpty())
        assertTrue(shown().isEmpty()) // nothing was for sale
    }

    @Test
    fun theWornAvatarSaysSoAtOnce() = runTest(dispatcher) {
        profiles.publicProfiles.value = mapOf("me" to PublicProfile("Me", avatarId = "avatar_free"))
        val vm = viewModel(freeTarget, UnlockHost.STORE)
        runCurrent()
        vm.onAction(UnlockSheetAction.WearIt)

        assertTrue(vm.state.value.isWorn)
        assertTrue(profiles.avatarUpdates.isEmpty())
    }

    @Test
    fun anOwnedSoundIsLoggedWithNotWornOrBought() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("sound_tuba")
        val vm = viewModel(UnlockTarget.Item("sound_tuba"), UnlockHost.STORE)
        val events = events(vm)
        runCurrent()

        vm.onAction(UnlockSheetAction.WearIt)
        vm.onAction(UnlockSheetAction.Buy)
        vm.onAction(UnlockSheetAction.WatchAd)
        vm.onAction(UnlockSheetAction.LogWithIt)
        runCurrent()

        assertTrue(profiles.avatarUpdates.isEmpty() && store.bought.isEmpty())
        assertEquals(
            listOf<UnlockSheetEvent>(UnlockSheetEvent.LogWith(CosmeticPick("sound_tuba", CosmeticType.SOUND))),
            events,
        )
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.CosmeticUsed(CosmeticType.SOUND, AnalyticsEvent.CosmeticUse.LOG)),
            tracked.toList(),
        )
    }

    @Test
    fun aSubscribersPackSaysWhatIsBoughtAndWhatIsIncluded() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king", "sound_tuba")
        cosmetics.entitlements.value = Entitlements(setOf("avatar_king"), allAccessUntilMillis = nowMs + 1)
        val vm = viewModel(UnlockTarget.Pack("pack_royal"), UnlockHost.STORE)
        runCurrent()

        assertEquals(UnlockStep.Usable, vm.step)
        assertEquals(
            listOf("King" to false, "Tuba" to true),
            vm.state.value.preview?.items?.map { it.name to it.isIncluded },
        )
    }

    @Test
    fun aSubscriberIsNeverSoldAPack() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king") // the tuba isn't covered
        cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = nowMs + 1)
        val vm = viewModel(UnlockTarget.Pack("pack_royal"), UnlockHost.STORE)
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()

        assertEquals(UnlockStep.Usable, vm.step)
        assertTrue(store.bought.isEmpty())
    }

    @Test
    fun anItemThatLapsesWhileOpenIsForSaleAgain() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king")
        val vm = viewModel(host = UnlockHost.STORE)
        runCurrent()
        assertEquals(UnlockStep.Usable, vm.step)

        cosmetics.owned.value = emptySet()
        runCurrent()
        assertEquals(UnlockStep.Choosing to BuyOption.Price("€0,99"), vm.step to vm.state.value.buy)
    }

    @Test
    fun withoutACatalogTheBundledItemsStillOpen() = runTest(dispatcher) {
        cosmetics.catalog.value = emptyList()
        val vm = viewModel(UnlockTarget.Item("avatar_free_bean"), UnlockHost.STORE)
        runCurrent()

        assertEquals(UnlockStep.Usable to "Bean Bandit", vm.step to vm.state.value.preview?.name)
    }
}
