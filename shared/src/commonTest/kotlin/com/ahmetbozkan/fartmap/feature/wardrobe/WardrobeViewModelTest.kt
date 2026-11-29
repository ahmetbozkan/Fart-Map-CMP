package com.ahmetbozkan.fartmap.feature.wardrobe

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.feature.wardrobe.presentation.WardrobeAction
import com.ahmetbozkan.fartmap.feature.wardrobe.presentation.WardrobeEvent
import com.ahmetbozkan.fartmap.feature.wardrobe.presentation.WardrobeViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** STORY-01-06-02 acceptance 3 and 4: the Wardrobe's states and actions. */
@OptIn(ExperimentalCoroutinesApi::class)
class WardrobeViewModelTest {
    private val sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.LINKED, AgeBand.ADULT))
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val king = CosmeticItem("avatar_king", CosmeticType.AVATAR, "King", false, true, 50)
    private val tuba = CosmeticItem("sound_tuba", CosmeticType.SOUND, "Tuba", false, true, 50)
    private val royal = CosmeticPack("pack_royal", "Royal", null, listOf("avatar_king", "sound_tuba"), 1, true)
    private val cosmetics = FakeCosmeticRepository(
        catalog = StarterCosmetics.items + king + tuba,
        packs = listOf(royal),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = WardrobeViewModel(sessions, cosmetics, network, AnalyticsTracker { tracked += it })

    private fun TestScope.events(vm: WardrobeViewModel): List<WardrobeEvent> {
        val events = mutableListOf<WardrobeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    @Test
    fun listsEverySectionWithItsStatus() = runTest {
        cosmetics.owned.value = setOf("sound_tuba")
        val state = viewModel().state.value

        assertFalse(state.loading)
        assertEquals(
            listOf("avatar_free_bean", "avatar_free_cloud", "avatar_king"),
            state.avatars.map { it.item.id },
        )
        assertEquals(CosmeticStatus.LOCKED, state.avatars.last().status)
        assertEquals(CosmeticStatus.OWNED, state.sounds.single { it.item.id == "sound_tuba" }.status)
        assertEquals(listOf("pack_royal"), state.packs.map { it.pack.id })
        assertEquals(listOf("King", "Tuba"), state.packs.single().itemNames)
        assertEquals(CosmeticStatus.LOCKED, state.packs.single().status)
    }

    @Test
    fun loadingUntilTheCatalogAndTheOwnedSetArrive() = runTest {
        cosmetics.catalog.value = null
        cosmetics.owned.value = null
        val vm = viewModel()
        assertTrue(vm.state.value.loading)

        cosmetics.catalog.value = listOf(king)
        assertTrue(vm.state.value.loading)

        cosmetics.owned.value = emptySet()
        assertFalse(vm.state.value.loading)
    }

    @Test
    fun packsMayArriveLater() = runTest {
        cosmetics.packs.value = null
        val vm = viewModel()

        assertFalse(vm.state.value.loading)
        assertFalse(vm.state.value.packsLoaded) // no "no packs" note while they load
        assertTrue(vm.state.value.packs.isEmpty())

        cosmetics.packs.value = listOf(royal)
        assertTrue(vm.state.value.packsLoaded)
        assertEquals(1, vm.state.value.packs.size)
    }

    @Test
    fun anEmptyCatalogFallsBackToTheStarterItemsAndNoPacks() = runTest {
        cosmetics.catalog.value = emptyList()
        cosmetics.packs.value = emptyList()
        val state = viewModel().state.value

        assertEquals(StarterCosmetics.items.count { it.type == CosmeticType.AVATAR }, state.avatars.size)
        assertEquals(StarterCosmetics.items.count { it.type == CosmeticType.SOUND }, state.sounds.size)
        assertTrue(state.packsLoaded)
        assertTrue(state.packs.isEmpty())
    }

    @Test
    fun offlineAtOpenShowsTheNote() = runTest {
        network.online = false

        assertTrue(viewModel().state.value.offline)
    }

    @Test
    fun lockedTapsOpenTheSheetAndUsableTapsDoNothing() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Item("avatar_king")))
        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Item("avatar_free_bean")))
        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Pack("pack_royal")))
        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Item("unknown")))

        assertEquals(
            listOf<WardrobeEvent>(
                WardrobeEvent.OpenUnlock(UnlockTarget.Item("avatar_king")),
                WardrobeEvent.OpenUnlock(UnlockTarget.Pack("pack_royal")),
            ),
            events,
        )
    }

    @Test
    fun anOwnedPackOrItemOpensNothing() = runTest {
        cosmetics.owned.value = setOf("avatar_king", "sound_tuba")
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Pack("pack_royal")))
        vm.onAction(WardrobeAction.EntryTapped(UnlockTarget.Item("avatar_king")))

        assertTrue(events.isEmpty())
    }

    @Test
    fun hearItPlaysAnySoundAndBackCloses() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(WardrobeAction.PreviewSound("sound_tuba"))
        vm.onAction(WardrobeAction.PreviewSound("sound_free_squeak"))
        vm.onAction(WardrobeAction.Back)

        assertEquals(
            listOf(
                WardrobeEvent.PlaySound("sound_tuba"),
                WardrobeEvent.PlaySound("sound_free_squeak"),
                WardrobeEvent.Close,
            ),
            events,
        )
    }

    @Test
    fun openingTracksWardrobeOpenedOnce() = runTest {
        val vm = viewModel()
        cosmetics.owned.value = setOf("x")
        vm.onAction(WardrobeAction.PreviewSound("sound_tuba"))

        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.WardrobeOpened), tracked)
        assertTrue(AnalyticsEvent.WardrobeOpened.params.isEmpty())
    }
}
