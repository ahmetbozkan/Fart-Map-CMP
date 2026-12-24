package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.lifecycle.ViewModelStore
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.SheetOptions
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** `20-store/screens/unlock-sheet.md`: only the server unlocks; purchases and ads just move the sheet along. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetViewModelTest : UnlockSheetTestBase() {
    // Opening.

    @Test
    fun aLockedItemOffersBuyAndAdAndTracksOnce() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        cosmetics.owned.value = setOf("other") // a later unrelated update
        runCurrent()

        assertEquals(UnlockStep.Choosing, vm.step)
        assertEquals("King" to "Long may he reign.", vm.state.value.preview?.let { it.name to it.description })
        assertEquals(BuyOption.Price("€0,99"), vm.state.value.buy)
        assertEquals(AdOption.Available, vm.state.value.ad)
        assertEquals(listOf(AnalyticsEvent.CosmeticSheetShown(CosmeticType.AVATAR, SheetOptions.BUY_AD)), shown())
    }

    @Test
    fun aLockedSoundCanBeHeard() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Item("sound_tuba"))
        val events = events(vm)
        runCurrent()

        vm.onAction(UnlockSheetAction.PreviewSound)
        runCurrent()

        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.PlaySound("sound_tuba")), events)
    }

    @Test
    fun aPackListsItsItemsMarksOwnedOnesAndHasNoAd() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king")
        val vm = viewModel(UnlockTarget.Pack("pack_royal"), UnlockHost.STORE)
        runCurrent()

        val preview = vm.state.value.preview
        assertEquals(listOf("King" to true, "Tuba" to false), preview?.items?.map { it.name to it.isOwned })
        assertEquals(1, preview?.ownedCount)
        assertEquals(BuyOption.Price("€2,99"), vm.state.value.buy)
        assertEquals(AdOption.Hidden, vm.state.value.ad)
        assertEquals("pack" to "buy", shown().single().params.let { it["item_type"] to it["options"] })
    }

    @Test
    fun theProfileHasNoAdOptionAndIgnoresTokens() = runTest(dispatcher) {
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king")))
        val vm = viewModel(host = UnlockHost.PROFILE)
        val events = events(vm)
        runCurrent()

        assertEquals(UnlockStep.Choosing, vm.step)
        assertEquals(AdOption.Hidden, vm.state.value.ad)
        assertTrue(events.isEmpty())
    }

    @Test
    fun theAdOptionIsHiddenWithoutAdsOrForItemsTheyDoNotUnlock() = runTest(dispatcher) {
        cosmetics.catalog.value = listOf(king.copy(rewardedUnlockable = false), tuba)
        val notUnlockable = viewModel()
        runCurrent()
        assertEquals(AdOption.Hidden, notUnlockable.state.value.ad)

        ads.isAvailable = false
        val noAds = viewModel(UnlockTarget.Item("sound_tuba"))
        runCurrent()
        assertEquals(AdOption.Hidden, noAds.state.value.ad)
    }

    @Test
    fun anUnknownOrRetiredUnownedTargetIsMissing() = runTest(dispatcher) {
        cosmetics.packs.value = listOf(royal.copy(isActive = false))
        val targets = listOf(
            UnlockTarget.Item("avatar_ghost"),
            UnlockTarget.Item("avatar_old"),
            UnlockTarget.Pack("pack_ghost"),
            UnlockTarget.Pack("pack_royal"),
        )
        val sheets = targets.map { viewModel(it) }
        runCurrent()

        assertTrue(sheets.all { it.step == UnlockStep.Missing })
        assertTrue(shown().isEmpty())
    }

    @Test
    fun aTargetUsableAtOpenReturnsAtOnceWithoutSuccessCopyOrAnalytics() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king", "avatar_old")
        listOf("avatar_king", "avatar_old", "avatar_free").forEach { id ->
            val vm = viewModel(UnlockTarget.Item(id))
            val events = events(vm)
            runCurrent()
            assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Item(id))), events)
            assertEquals(UnlockStep.Loading, vm.step)
        }
        assertTrue(shown().isEmpty())
    }

    @Test
    fun nothingResolvesWhileTheOwnedSetHasNotArrived() = runTest(dispatcher) {
        cosmetics.owned.value = null
        val vm = viewModel()
        runCurrent()

        assertEquals(UnlockStep.Loading, vm.step)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun tokensThatNeverLoadDoNotBlockBuying() = runTest(dispatcher) {
        unlocks.unlocks.value = null
        val vm = viewModel()
        runCurrent()

        assertEquals(UnlockStep.Choosing, vm.step)
        assertEquals(BuyOption.Price("€0,99"), vm.state.value.buy)
    }

    @Test
    fun aSubscriptionOrMissingProductNeverBecomesAPrice() = runTest(dispatcher) {
        store.products = AppResult.Success(listOf(StoreProduct("avatar_king", "€1,99", PlanPeriod.MONTHLY)))
        val vm = viewModel()
        runCurrent()

        assertEquals(BuyOption.Unavailable, vm.state.value.buy)
        assertEquals(SheetOptions.AD, shown().single().options)
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertTrue(store.bought.isEmpty())
    }

    // Offline.

    @Test
    fun offlineBlocksBothAndComesBackWithTheConnection() = runTest(dispatcher) {
        network.online = false
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        vm.onAction(UnlockSheetAction.WatchAd)
        runCurrent()

        assertTrue(vm.state.value.isOffline)
        assertEquals(UnlockStep.Choosing, vm.step)
        assertTrue(store.bought.isEmpty() && ads.watched.isEmpty())
        assertEquals(SheetOptions.NONE, shown().single().options)

        network.online = true
        advanceTimeBy(UnlockSheetViewModel.RECONNECT_CHECK.inWholeMilliseconds + 1)
        assertEquals(false, vm.state.value.isOffline)
        assertEquals(BuyOption.Price("€0,99"), vm.state.value.buy)
        assertEquals(1, shown().size)
    }

    // Buying.

    @Test
    fun onlyTheServerMirrorUnlocksAPurchase() = runTest(dispatcher) {
        val vm = viewModel()
        val events = events(vm)
        runCurrent()

        vm.onAction(UnlockSheetAction.Buy)
        vm.onAction(UnlockSheetAction.Buy) // a double tap
        runCurrent()
        assertEquals(listOf<PurchaseTarget>(PurchaseTarget.Item("avatar_king", CosmeticType.AVATAR)), store.bought)
        // The store said Unlocked, the owned set doesn't yet.
        assertEquals(UnlockStep.Unlocking(UnlockPath.BUY), vm.step)

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
        assertTrue(events.isEmpty())
        passReturnDelay()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)

        cosmetics.owned.value = setOf("avatar_king", "x") // later updates never repeat it
        passReturnDelay()
        assertEquals(1, events.size)
    }

    @Test
    fun aServerUpdateWaitsWhileTheStoreSheetIsUp() = runTest(dispatcher) {
        val progress = MutableSharedFlow<PurchaseProgress>()
        store.progress = progress
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Busy(UnlockPath.BUY), vm.step)

        progress.emit(PurchaseProgress.Unlocking)
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
    }

    @Test
    fun aPackIsBoughtWholeAndUnlocksOnlyWhenEveryItemIsOwned() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Pack("pack_royal"), UnlockHost.STORE)
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(PurchaseTarget.Pack("pack_royal", setOf("avatar_king", "sound_tuba")), store.bought.single())

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Unlocking(UnlockPath.BUY), vm.step)
        cosmetics.owned.value = setOf("avatar_king", "sound_tuba")
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
    }

    @Test
    fun cancellingIsNotAnErrorAndAFailureLeavesANote() = runTest(dispatcher) {
        store.progress = flowOf(PurchaseProgress.InStore, PurchaseProgress.Cancelled)
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.Choosing to null, vm.step to vm.state.value.note)

        store.progress = flowOf(PurchaseProgress.InStore, PurchaseProgress.Failed(AppError.StoreUnavailable))
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.Choosing to UnlockNote.PURCHASE_FAILED, vm.step to vm.state.value.note)
    }

    @Test
    fun aPaidPurchaseIsNeverOfferedAgainWhileItIsLate() = runTest(dispatcher) {
        val ends = mapOf("avatar_king" to PurchaseProgress.Delayed, "sound_tuba" to PurchaseProgress.PaymentPending)
        for ((id, end) in ends) {
            store.bought.clear()
            store.progress = flowOf(PurchaseProgress.InStore, end)
            val vm = viewModel(UnlockTarget.Item(id))
            runCurrent()
            vm.onAction(UnlockSheetAction.Buy)
            runCurrent()
            vm.onAction(UnlockSheetAction.Buy)
            cosmetics.owned.value = setOf("other") // an update must not bring the options back
            runCurrent()

            val expected =
                if (end == PurchaseProgress.Delayed) UnlockStep.Late(UnlockPath.BUY) else UnlockStep.PaymentPending
            assertEquals(expected, vm.step)
            assertEquals(1, store.bought.size)

            // Closed and opened again: it resumes the wait, for the item itself.
            val reopened = viewModel(UnlockTarget.Item(id))
            runCurrent()
            reopened.onAction(UnlockSheetAction.Buy)
            runCurrent()
            assertEquals(expected, reopened.step)
            assertEquals(1, store.bought.size)

            cosmetics.owned.value = setOf(id)
            runCurrent()
            assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
        }
    }

    // Restoring.

    @Test
    fun alreadyBoughtRestoresOnlyOnATap() = runTest(dispatcher) {
        store.progress = flowOf(PurchaseProgress.InStore, PurchaseProgress.AlreadyOwned)
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.Restore) // not offered yet
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.AlreadyOwned to 0, vm.step to store.restores)

        vm.onAction(UnlockSheetAction.DeclineRestore)
        assertEquals(UnlockStep.Choosing, vm.step)

        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        vm.onAction(UnlockSheetAction.Restore)
        runCurrent()
        assertEquals(UnlockStep.Restoring to 1, vm.step to store.restores)
        assertEquals(
            listOf(AnalyticsEvent.PurchasesRestored(AnalyticsEvent.RestoreSource.UNLOCK_SHEET, "completed")),
            tracked.filterIsInstance<AnalyticsEvent.PurchasesRestored>(),
        )
        advanceTimeBy(UnlockSheetViewModel.RESTORE_WAIT.inWholeMilliseconds + 1)
        assertEquals(UnlockStep.RestoreLate, vm.step) // nothing was charged, so never "You paid"
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
    }

    @Test
    fun restoringALatePurchaseWaitsAgainAsPaid() = runTest(dispatcher) {
        store.progress = flowOf(PurchaseProgress.InStore, PurchaseProgress.Delayed)
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()

        store.restoreResult = AppResult.Failure(AppError.Timeout)
        vm.onAction(UnlockSheetAction.Restore)
        runCurrent()
        assertEquals(UnlockStep.Late(UnlockPath.BUY) to UnlockNote.RESTORE_FAILED, vm.step to vm.state.value.note)

        store.restoreResult = AppResult.Success(Unit)
        vm.onAction(UnlockSheetAction.Restore)
        runCurrent()
        assertEquals(UnlockStep.Unlocking(UnlockPath.BUY), vm.step)
        advanceTimeBy(UnlockSheetViewModel.RESTORE_WAIT.inWholeMilliseconds + 1)
        assertEquals(UnlockStep.Late(UnlockPath.BUY), vm.step)
    }

    // Ads.

    @Test
    fun onlyTheTokenUnlocksAnAdWhileLogging() = runTest(dispatcher) {
        val vm = viewModel()
        val events = events(vm)
        runCurrent()
        vm.onAction(UnlockSheetAction.WatchAd)
        runCurrent()
        assertEquals(listOf(king), ads.watched)
        assertEquals(UnlockStep.Unlocking(UnlockPath.AD), vm.step)

        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king")))
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.AD), vm.step)
        passReturnDelay()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
    }

    @Test
    fun aTokenForAnotherItemUnlocksNothing() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.WatchAd)
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("sound_tuba"), token("avatar_king", usable = false)))
        runCurrent()

        assertEquals(UnlockStep.Unlocking(UnlockPath.AD), vm.step)
    }

    @Test
    fun anAdThatEndsWithoutAReward() = runTest(dispatcher) {
        val vm = viewModel()
        runCurrent()
        val ends = listOf(
            RewardProgress.Dismissed to null,
            RewardProgress.NoAd to UnlockNote.NO_AD,
            RewardProgress.NotAllowed to UnlockNote.ADS_NOT_ALLOWED,
            RewardProgress.Failed(AppError.Timeout) to UnlockNote.AD_FAILED,
        )
        for ((end, note) in ends) {
            ads.progress = flowOf(RewardProgress.InAd, end)
            vm.onAction(UnlockSheetAction.WatchAd)
            runCurrent()
            assertEquals(UnlockStep.Choosing to note, vm.step to vm.state.value.note)
            assertEquals(AdOption.Available, vm.state.value.ad)
        }
    }

    @Test
    fun theAdLimitShowsWhenTheNextOneIsBack() = runTest(dispatcher) {
        unlocks.unlocks.value = RewardedUnlocks(
            listOf(token("a", 3, usable = false), token("b", 9, usable = false), token("c", 20, usable = false)),
        )
        val vm = viewModel()
        runCurrent()

        assertEquals(AdOption.LimitReached(3, ClockTime("21:00", isTomorrow = false)), vm.state.value.ad)
        vm.onAction(UnlockSheetAction.WatchAd)
        runCurrent()
        assertTrue(ads.watched.isEmpty())
        assertEquals(SheetOptions.BUY, shown().single().options)
    }

    @Test
    fun theServersAdLimitWinsOverAStaleList() = runTest(dispatcher) {
        ads.progress = flowOf(RewardProgress.CapReached(nowMs + 7.hours.inWholeMilliseconds))
        val vm = viewModel()
        runCurrent()
        vm.onAction(UnlockSheetAction.WatchAd)
        runCurrent()
        assertEquals(AdOption.LimitReached(3, ClockTime("01:00", isTomorrow = true)), vm.state.value.ad)

        ads.progress = flowOf(RewardProgress.CapReached(null))
        val off = viewModel()
        runCurrent()
        off.onAction(UnlockSheetAction.WatchAd)
        runCurrent()
        assertEquals(AdOption.Hidden, off.state.value.ad)
    }

    @Test
    fun aTokenThatWasThereBeforeTheSheetClosesQuietly() = runTest(dispatcher) {
        unlocks.unlocks.value = null
        val vm = viewModel()
        val events = events(vm)
        runCurrent()
        assertEquals(UnlockStep.Choosing to AdOption.Hidden, vm.step to vm.state.value.ad)

        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king")))
        runCurrent()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
        assertEquals(UnlockStep.Choosing, vm.step)
    }

    // The Store.

    @Test
    fun aTokenInTheStoreOffersLogWithItAndBuying() = runTest(dispatcher) {
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king", inHours = 5)))
        val vm = viewModel(host = UnlockHost.STORE)
        val events = events(vm)
        runCurrent()
        val byAd = UnlockStep.Unlocked(UnlockPath.AD, ClockTime("23:00", isTomorrow = false))
        assertEquals(byAd, vm.step)
        assertEquals(SheetOptions.BUY, shown().single().options)

        vm.onAction(UnlockSheetAction.WearIt) // never for an ad's unlock
        vm.onAction(UnlockSheetAction.LogWithIt)
        runCurrent()
        assertTrue(profiles.avatarUpdates.isEmpty())
        assertEquals(
            listOf<UnlockSheetEvent>(UnlockSheetEvent.LogWith(CosmeticPick("avatar_king", CosmeticType.AVATAR))),
            events,
        )

        store.progress = flowOf(PurchaseProgress.Failed(AppError.Unknown))
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(byAd to UnlockNote.PURCHASE_FAILED, vm.step to vm.state.value.note)

        store.progress = flowOf(PurchaseProgress.AlreadyOwned)
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        vm.onAction(UnlockSheetAction.DeclineRestore)
        assertEquals(byAd, vm.step)

        store.progress = flowOf(PurchaseProgress.Unlocking)
        vm.onAction(UnlockSheetAction.Buy)
        runCurrent()
        assertEquals(UnlockStep.Unlocking(UnlockPath.BUY), vm.step) // the token doesn't pass for the purchase
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockStep.Unlocked(UnlockPath.BUY), vm.step)
    }

    @Test
    fun aPurchaseInTheStoreStaysOpenAndCanBeWorn() = runTest(dispatcher) {
        val vm = viewModel(host = UnlockHost.STORE)
        val events = events(vm)
        runCurrent()
        vm.onAction(UnlockSheetAction.WearIt) // still locked
        cosmetics.owned.value = setOf("avatar_king")
        passReturnDelay()
        assertTrue(events.isEmpty() && profiles.avatarUpdates.isEmpty())

        vm.onAction(UnlockSheetAction.WearIt)
        vm.onAction(UnlockSheetAction.WearIt)
        assertEquals(listOf("me" to "avatar_king"), profiles.avatarUpdates)
        assertTrue(vm.state.value.isWorn)
        assertEquals(
            listOf(AnalyticsEvent.CosmeticUsed(CosmeticType.AVATAR, AnalyticsEvent.CosmeticUse.WEAR)),
            tracked.filterIsInstance<AnalyticsEvent.CosmeticUsed>(),
        )
    }

    @Test
    fun aTokenThatRunsOutBringsTheOptionsBack() = runTest(dispatcher) {
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king")))
        val vm = viewModel(host = UnlockHost.STORE)
        runCurrent()
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king", usable = false)))
        runCurrent()

        assertEquals(UnlockStep.Choosing to AdOption.Available, vm.step to vm.state.value.ad)
    }

    @Test
    fun anAvatarThatCouldNotBePutOnSaysSo() = runTest(dispatcher) {
        profiles.avatarUpdateError = AppError.Unknown
        val vm = viewModel(host = UnlockHost.STORE)
        runCurrent()
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        vm.onAction(UnlockSheetAction.WearIt)

        assertEquals(UnlockNote.WEAR_FAILED to false, vm.state.value.note to vm.state.value.isWorn)
        assertTrue(tracked.none { it is AnalyticsEvent.CosmeticUsed })
    }

    // Guests.

    @Test
    fun aGuestsPurchaseWaitsForDone() = runTest(dispatcher) {
        sessions.set(active(SessionState.Kind.ANONYMOUS))
        val vm = viewModel()
        val events = events(vm)
        runCurrent()
        vm.onAction(UnlockSheetAction.Done) // nothing to be done with yet
        cosmetics.owned.value = setOf("avatar_king")
        passReturnDelay()
        assertTrue(vm.state.value.isGuest)
        assertTrue(events.isEmpty())

        vm.onAction(UnlockSheetAction.Done)
        runCurrent()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
    }

    @Test
    fun aGuestsAdReturnsByItself() = runTest(dispatcher) {
        sessions.set(active(SessionState.Kind.ANONYMOUS))
        val vm = viewModel()
        val events = events(vm)
        runCurrent()
        vm.onAction(UnlockSheetAction.WatchAd)
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("avatar_king")))
        passReturnDelay()

        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
    }

    @Test
    fun linkingAfterAPurchase() = runTest(dispatcher) {
        sessions.set(active(SessionState.Kind.ANONYMOUS))
        val vm = viewModel()
        val events = events(vm)
        runCurrent()
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()

        for ((result, note) in listOf(
            AppResult.Failure(AppError.Conflict) to UnlockNote.LINK_CONFLICT,
            AppResult.Failure(AppError.Unknown) to UnlockNote.LINK_FAILED,
            AppResult.Success(LinkOutcome.CANCELLED) to null,
        )) {
            sessions.linkResult = result
            vm.onAction(UnlockSheetAction.LinkAccount)
            runCurrent()
            assertEquals(note, vm.state.value.note)
            assertTrue(events.isEmpty())
        }

        sessions.linkResult = AppResult.Success(LinkOutcome.LINKED)
        vm.onAction(UnlockSheetAction.LinkAccount)
        runCurrent()
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(kingTarget)), events)
        assertEquals(1, tracked.filterIsInstance<AnalyticsEvent.AccountLinked>().size)
    }

    // Analytics.

    @Test
    fun aSheetClosedBeforeThePriceArrivedIsStillCounted() = runTest(dispatcher) {
        store.productsGate = CompletableDeferred()
        val viewModels = ViewModelStore()
        val vm = viewModel().also { viewModels.put("sheet", it) }
        runCurrent()
        assertEquals(BuyOption.Loading, vm.state.value.buy)
        assertTrue(shown().isEmpty())

        viewModels.clear()

        assertEquals(SheetOptions.AD, shown().single().options)
    }
}
