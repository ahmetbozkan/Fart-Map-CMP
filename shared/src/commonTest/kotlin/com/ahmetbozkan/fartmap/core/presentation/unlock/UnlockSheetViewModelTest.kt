package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** STORY-01-06-02 acceptance 6 and 8: the unlock sheet shell reacts to the server mirror only. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sessions = InMemorySessionRepository(
        SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
    )
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()

    private val king = CosmeticItem(
        "avatar_king",
        CosmeticType.AVATAR,
        "King",
        isFree = false,
        isActive = true,
        sortOrder = 1,
        description = "Long may he reign.",
    )
    private val tuba = CosmeticItem(
        "sound_tuba",
        CosmeticType.SOUND,
        "Tuba",
        isFree = false,
        isActive = true,
        sortOrder = 2,
        description = "Brass section, one member.",
    )
    private val freeAvatar = CosmeticItem("avatar_free", CosmeticType.AVATAR, "Bean", true, true, 0)
    private val retired = CosmeticItem("avatar_old", CosmeticType.AVATAR, "Old", false, false, 3)
    private val royal = CosmeticPack(
        "pack_royal",
        "Royal Court",
        "Crowns.",
        listOf("avatar_king", "sound_tuba"),
        1,
        true
    )

    private val cosmetics = FakeCosmeticRepository(
        catalog = listOf(king, tuba, freeAvatar, retired),
        packs = listOf(royal),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(target: UnlockTarget) =
        UnlockSheetViewModel(target, sessions, cosmetics, network, AnalyticsTracker { tracked += it })

    private fun TestScope.events(vm: UnlockSheetViewModel): List<UnlockSheetEvent> {
        val events = mutableListOf<UnlockSheetEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun shown() = tracked.filterIsInstance<AnalyticsEvent.CosmeticSheetShown>()

    @Test
    fun aLockedItemIsReadyWithItsPreviewAndTracksOnce() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Item("avatar_king"))
        runCurrent()
        cosmetics.owned.value = setOf("other") // a later unrelated update
        runCurrent()

        assertEquals(UnlockPhase.READY, vm.state.value.phase)
        assertEquals(UnlockPreview(CosmeticType.AVATAR, "King", "Long may he reign."), vm.state.value.preview)
        assertEquals(
            listOf(AnalyticsEvent.CosmeticSheetShown(CosmeticType.AVATAR, AnalyticsEvent.SheetOptions.NONE)),
            shown()
        )
        assertEquals("avatar", shown().single().params["item_type"])
        assertEquals("none", shown().single().params["options"])
    }

    @Test
    fun aLockedSoundCanBeHeard() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Item("sound_tuba"))
        val events = events(vm)
        runCurrent()

        vm.onAction(UnlockSheetAction.PreviewSound)

        assertEquals("sound_tuba", vm.state.value.preview?.soundId)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.PlaySound("sound_tuba")), events)
    }

    @Test
    fun aPackPreviewListsItsItemsAndTracksAsPack() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Pack("pack_royal"))
        runCurrent()

        assertEquals(UnlockPhase.READY, vm.state.value.phase)
        assertEquals(listOf("King", "Tuba"), vm.state.value.preview?.itemNames)
        assertNull(vm.state.value.preview?.itemType)
        assertNull(vm.state.value.preview?.soundId)
        assertEquals("pack", shown().single().params["item_type"])
    }

    @Test
    fun offlineAtOpenShowsTheOfflinePhase() = runTest(dispatcher) {
        network.online = false
        val vm = viewModel(UnlockTarget.Item("avatar_king"))
        runCurrent()

        assertEquals(UnlockPhase.OFFLINE, vm.state.value.phase)
        assertEquals("King", vm.state.value.preview?.name)
    }

    @Test
    fun anUnknownOrRetiredUnownedTargetIsMissing() = runTest(dispatcher) {
        val unknown = viewModel(UnlockTarget.Item("avatar_ghost"))
        val old = viewModel(UnlockTarget.Item("avatar_old"))
        val noPack = viewModel(UnlockTarget.Pack("pack_ghost"))
        runCurrent()

        assertEquals(UnlockPhase.MISSING, unknown.state.value.phase)
        assertEquals(UnlockPhase.MISSING, old.state.value.phase)
        assertEquals(UnlockPhase.MISSING, noPack.state.value.phase)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun anInactivePackIsMissingUnlessOwned() = runTest(dispatcher) {
        cosmetics.packs.value = listOf(royal.copy(isActive = false))
        val vm = viewModel(UnlockTarget.Pack("pack_royal"))
        runCurrent()

        assertEquals(UnlockPhase.MISSING, vm.state.value.phase)
    }

    @Test
    fun aRetiredButOwnedItemOpensAsUsableNotMissing() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_old")
        val vm = viewModel(UnlockTarget.Item("avatar_old"))
        val events = events(vm)
        runCurrent()

        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Item("avatar_old"))), events)
        assertEquals(UnlockPhase.LOADING, vm.state.value.phase)
    }

    @Test
    fun theServerMirrorUnlocksAfterTheDelay() = runTest(dispatcher) {
        val target = UnlockTarget.Item("avatar_king")
        val vm = viewModel(target)
        val events = events(vm)
        runCurrent()

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockPhase.UNLOCKED, vm.state.value.phase)
        assertTrue(events.isEmpty())

        advanceTimeBy(UnlockSheetViewModel.UNLOCK_RETURN_DELAY.inWholeMilliseconds + 1)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(target)), events)

        cosmetics.owned.value = setOf("avatar_king", "x") // later updates never repeat it
        runCurrent()
        assertEquals(1, events.size)
    }

    @Test
    fun theUnlockAlsoWorksFromOffline() = runTest(dispatcher) {
        network.online = false
        val vm = viewModel(UnlockTarget.Item("avatar_king"))
        val events = events(vm)
        runCurrent()

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockPhase.UNLOCKED, vm.state.value.phase)
        advanceTimeBy(UnlockSheetViewModel.UNLOCK_RETURN_DELAY.inWholeMilliseconds + 1)
        assertEquals(1, events.filterIsInstance<UnlockSheetEvent.Unlocked>().size)
    }

    @Test
    fun aTargetUsableAtOpenReturnsAtOnceWithoutSuccessCopyOrAnalytics() = runTest(dispatcher) {
        cosmetics.owned.value = setOf("avatar_king")
        val owned = viewModel(UnlockTarget.Item("avatar_king"))
        val free = viewModel(UnlockTarget.Item("avatar_free"))
        val ownedEvents = events(owned)
        val freeEvents = events(free)
        runCurrent()

        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Item("avatar_king"))), ownedEvents)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Item("avatar_free"))), freeEvents)
        assertEquals(UnlockPhase.LOADING, owned.state.value.phase)
        assertEquals(UnlockPhase.LOADING, free.state.value.phase)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun anItemTurningFreeWhileOpenReturnsWithoutSuccessCopy() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Item("avatar_king"))
        val events = events(vm)
        runCurrent()

        cosmetics.catalog.value = listOf(king.copy(isFree = true), tuba)
        runCurrent()

        assertEquals(UnlockPhase.READY, vm.state.value.phase)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Item("avatar_king"))), events)
    }

    @Test
    fun aPackUnlocksOnlyWhenEveryItemIsOwned() = runTest(dispatcher) {
        val vm = viewModel(UnlockTarget.Pack("pack_royal"))
        val events = events(vm)
        runCurrent()

        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockPhase.READY, vm.state.value.phase)

        cosmetics.owned.value = setOf("avatar_king", "sound_tuba")
        runCurrent()
        assertEquals(UnlockPhase.UNLOCKED, vm.state.value.phase)
        advanceTimeBy(UnlockSheetViewModel.UNLOCK_RETURN_DELAY.inWholeMilliseconds + 1)
        assertEquals(listOf<UnlockSheetEvent>(UnlockSheetEvent.Unlocked(UnlockTarget.Pack("pack_royal"))), events)
    }

    @Test
    fun aPackWithAnItemTheCatalogDoesNotKnowStaysLockedUntilThatIdIsOwned() = runTest(dispatcher) {
        cosmetics.packs.value = listOf(royal.copy(itemIds = listOf("avatar_king", "avatar_ghost")))
        val vm = viewModel(UnlockTarget.Pack("pack_royal"))
        runCurrent()

        assertEquals(listOf("King"), vm.state.value.preview?.itemNames)
        cosmetics.owned.value = setOf("avatar_king")
        runCurrent()
        assertEquals(UnlockPhase.READY, vm.state.value.phase)

        cosmetics.owned.value = setOf("avatar_king", "avatar_ghost")
        runCurrent()
        assertEquals(UnlockPhase.UNLOCKED, vm.state.value.phase)
    }

    @Test
    fun nothingResolvesWhileTheOwnedSetHasNotArrived() = runTest(dispatcher) {
        cosmetics.owned.value = null
        val vm = viewModel(UnlockTarget.Item("avatar_king"))
        runCurrent()

        assertEquals(UnlockPhase.LOADING, vm.state.value.phase)
        assertTrue(shown().isEmpty())
    }

    @Test
    fun eachOpenIsAFreshInstanceAndTracksItsOwnShow() = runTest(dispatcher) {
        val first = viewModel(UnlockTarget.Item("avatar_king"))
        runCurrent()
        val second = viewModel(UnlockTarget.Item("avatar_king"))
        runCurrent()

        assertEquals(UnlockPhase.READY, first.state.value.phase)
        assertEquals(UnlockPhase.READY, second.state.value.phase)
        assertEquals(2, shown().size)
    }
}
