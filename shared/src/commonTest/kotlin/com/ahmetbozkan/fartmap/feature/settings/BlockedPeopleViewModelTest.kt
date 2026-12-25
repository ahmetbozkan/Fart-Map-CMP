package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson
import com.ahmetbozkan.fartmap.feature.settings.domain.ObserveBlockedPeople
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleAction
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleEvent
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeoplePhase
import com.ahmetbozkan.fartmap.feature.settings.presentation.BlockedPeopleViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** STORY-01-07-02 acceptance 1–5: the block list screen and unblock. */
@OptIn(ExperimentalCoroutinesApi::class)
class BlockedPeopleViewModelTest {
    private val sessions = InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.LINKED, AgeBand.ADULT))
    private val safety = FakeSafetyRepository()
    private val profiles = FakeProfileRepository().apply {
        publicProfiles.value = mapOf("b" to PublicProfile("Breezy Bean 40"), "z" to PublicProfile("Zesty Tuba 12"))
    }
    private val network = FakeNetworkStatus()
    private val breezy = BlockedPerson("b", "Breezy Bean 40")
    private val zesty = BlockedPerson("z", "Zesty Tuba 12")

    private fun newViewModel() =
        BlockedPeopleViewModel(sessions, ObserveBlockedPeople(safety, profiles), safety, network)

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.recording(vm: BlockedPeopleViewModel): List<BlockedPeopleEvent> {
        val events = mutableListOf<BlockedPeopleEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun loadingUntilTheFirstSnapshotThenTheListOrEmpty() = runTest {
        val vm = newViewModel()
        assertEquals(BlockedPeoplePhase.LOADING, vm.state.value.phase)

        safety.emitBlocked("z", "b")
        assertEquals(BlockedPeoplePhase.LOADED, vm.state.value.phase)
        assertEquals(listOf(zesty, breezy), vm.state.value.people, "newest block first, not by name")

        safety.emitBlocked()
        assertEquals(BlockedPeoplePhase.EMPTY, vm.state.value.phase)
        assertTrue(vm.state.value.people.isEmpty())
    }

    @Test
    fun aFailedListenerShowsTheErrorAndRetrySubscribesAgain() = runTest {
        val vm = newViewModel()
        safety.failBlocked()
        assertEquals(BlockedPeoplePhase.ERROR, vm.state.value.phase)
        assertEquals(1, safety.observeCount)

        safety.resetReplay()
        vm.onAction(BlockedPeopleAction.Retry)
        assertEquals(2, safety.observeCount)
        assertEquals(BlockedPeoplePhase.LOADING, vm.state.value.phase)

        safety.emitBlocked("b")
        assertEquals(BlockedPeoplePhase.LOADED, vm.state.value.phase)
        assertEquals(listOf(breezy), vm.state.value.people)
    }

    @Test
    fun retryDoesNothingUnlessTheListFailed() = runTest {
        val vm = newViewModel()
        safety.emitBlocked("b")

        vm.onAction(BlockedPeopleAction.Retry)

        assertEquals(1, safety.observeCount)
    }

    @Test
    fun cancellingTheUnblockPromptWritesNothing() = runTest {
        val vm = newViewModel()
        safety.emitBlocked("b")

        vm.onAction(BlockedPeopleAction.UnblockTapped(breezy))
        assertEquals(breezy, vm.state.value.unblockPrompt)
        vm.onAction(BlockedPeopleAction.CancelUnblock)

        assertNull(vm.state.value.unblockPrompt)
        assertTrue(safety.unblocks.isEmpty())
    }

    @Test
    fun confirmingUnblocksOnceAndSaysSo() = runTest {
        val vm = newViewModel()
        val events = recording(vm)
        safety.emitBlocked("b", "z")

        vm.onAction(BlockedPeopleAction.UnblockTapped(zesty))
        vm.onAction(BlockedPeopleAction.ConfirmUnblock)
        vm.onAction(BlockedPeopleAction.ConfirmUnblock)

        assertEquals(listOf("me" to "z"), safety.unblocks)
        assertNull(vm.state.value.unblockPrompt)
        assertEquals(listOf<BlockedPeopleEvent>(BlockedPeopleEvent.Unblocked), events)

        // The listener reports the delete from the local cache: the row leaves.
        safety.emitBlocked("b")
        assertEquals(listOf(breezy), vm.state.value.people)
    }

    @Test
    fun aRefusedUnblockShowsTheError() = runTest {
        safety.result = AppResult.Failure(AppError.ValidationFailed("blocked_id"))
        val vm = newViewModel()
        val events = recording(vm)
        safety.emitBlocked("b")

        vm.onAction(BlockedPeopleAction.UnblockTapped(breezy))
        vm.onAction(BlockedPeopleAction.ConfirmUnblock)

        assertEquals(
            listOf<BlockedPeopleEvent>(BlockedPeopleEvent.ShowMessage(AppError.ValidationFailed("blocked_id"))),
            events,
        )
    }

    @Test
    fun thePromptClosesWhenItsPersonIsNoLongerBlocked() = runTest {
        val vm = newViewModel()
        safety.emitBlocked("b", "z")
        vm.onAction(BlockedPeopleAction.UnblockTapped(zesty))

        safety.emitBlocked("z")
        assertEquals(zesty, vm.state.value.unblockPrompt, "still blocked: the prompt stays")

        safety.emitBlocked("b")
        assertNull(vm.state.value.unblockPrompt)
    }

    @Test
    fun anEmptyPhoneCopyOfflineNeverSaysNobodyIsBlocked() = runTest {
        network.online = false
        val vm = newViewModel()

        safety.emitCachedBlocked()
        assertEquals(BlockedPeoplePhase.UNKNOWN, vm.state.value.phase)

        // Back online the server answers by itself.
        network.online = true
        safety.emitBlocked()
        assertEquals(BlockedPeoplePhase.EMPTY, vm.state.value.phase)
    }

    @Test
    fun anEmptyPhoneCopyOnlineWaitsForTheServerButNotForever() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val vm = newViewModel()
        safety.emitCachedBlocked()
        assertEquals(BlockedPeoplePhase.LOADING, vm.state.value.phase)

        advanceTimeBy(BlockedPeopleViewModel.ANSWER_TIMEOUT + 1.seconds)
        assertEquals(BlockedPeoplePhase.UNKNOWN, vm.state.value.phase)

        safety.emitBlocked("b")
        assertEquals(BlockedPeoplePhase.LOADED, vm.state.value.phase)
    }

    @Test
    fun theTimeoutLeavesAListAlone() = runTest {
        Dispatchers.setMain(UnconfinedTestDispatcher(testScheduler))
        val vm = newViewModel()
        safety.emitBlocked("b")

        advanceTimeBy(BlockedPeopleViewModel.ANSWER_TIMEOUT + 1.seconds)

        assertEquals(BlockedPeoplePhase.LOADED, vm.state.value.phase)
    }

    @Test
    fun offlineTheKnownListStaysWithABannerAndItsLastUnblockProvesNothing() = runTest {
        network.online = false
        val vm = newViewModel()

        safety.emitCachedBlocked("b")
        assertEquals(BlockedPeoplePhase.LOADED, vm.state.value.phase)
        assertTrue(vm.state.value.offline)

        // The phone's copy may have been incomplete.
        safety.emitCachedBlocked()
        assertEquals(BlockedPeoplePhase.UNKNOWN, vm.state.value.phase)
    }

    @Test
    fun onceConfirmedTheLastUnblockEmptiesTheListOfflineToo() = runTest {
        val vm = newViewModel()
        safety.emitBlocked("b")

        network.online = false
        safety.emitCachedBlocked()

        assertEquals(BlockedPeoplePhase.EMPTY, vm.state.value.phase)
    }

    @Test
    fun aRowOpensTheirProfileUnlessItCantBeRead() = runTest {
        val vm = newViewModel()
        val events = recording(vm)
        safety.emitBlocked("gone", "b")

        vm.onAction(BlockedPeopleAction.OpenPerson(BlockedPerson("gone", null)))
        assertTrue(events.isEmpty())
        vm.onAction(BlockedPeopleAction.OpenPerson(breezy))

        assertEquals(listOf<BlockedPeopleEvent>(BlockedPeopleEvent.OpenProfile("b")), events)
    }

    @Test
    fun backCloses() = runTest {
        val vm = newViewModel()
        val events = recording(vm)

        vm.onAction(BlockedPeopleAction.Back)

        assertEquals(listOf<BlockedPeopleEvent>(BlockedPeopleEvent.Close), events)
    }

    @Test
    fun aTransientLoadingSessionNeitherClosesNorResubscribes() = runTest {
        val active = sessions.session.value
        val vm = newViewModel()
        val events = recording(vm)
        safety.emitBlocked("b")

        sessions.set(SessionState.Loading)
        sessions.set(active)

        assertTrue(events.isEmpty())
        assertEquals(1, safety.observeCount)
        assertEquals(listOf(breezy), vm.state.value.people)
    }

    @Test
    fun aDifferentUserStartsFromAnEmptyLoadingList() = runTest {
        val vm = newViewModel()
        safety.emitBlocked("b")
        vm.onAction(BlockedPeopleAction.UnblockTapped(breezy))

        safety.resetReplay()
        sessions.set(SessionState.Active("other", SessionState.Kind.LINKED, AgeBand.ADULT))

        assertEquals(BlockedPeoplePhase.LOADING, vm.state.value.phase)
        assertTrue(vm.state.value.people.isEmpty())
        assertNull(vm.state.value.unblockPrompt)
        vm.onAction(BlockedPeopleAction.ConfirmUnblock)
        assertTrue(safety.unblocks.isEmpty(), "no stale prompt to confirm")
    }

    @Test
    fun theScreenClosesWhenTheSessionEnds() = runTest {
        val vm = newViewModel()
        val events = recording(vm)
        safety.emitBlocked("b")

        sessions.set(SessionState.SignedOut)

        assertEquals(listOf<BlockedPeopleEvent>(BlockedPeopleEvent.Close), events)
        vm.onAction(BlockedPeopleAction.UnblockTapped(breezy))
        vm.onAction(BlockedPeopleAction.ConfirmUnblock)
        assertTrue(safety.unblocks.isEmpty(), "no unblock without a session")
    }
}
