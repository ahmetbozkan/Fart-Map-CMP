package com.ahmetbozkan.fartmap.feature.rank

import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.ANONYMOUS
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.LINKED
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankAction
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankEvent
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankPhase
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankState
import com.ahmetbozkan.fartmap.feature.rank.presentation.RankViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

/** STORY-01-07-04 acceptance 9. */
@OptIn(ExperimentalCoroutinesApi::class)
class RankViewModelTest {
    private val guest = SessionState.Active("u1", ANONYMOUS, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(guest)
    private val stats = FakeUserStatsRepository()
    private val some = UserStats(fartsLogged = 3, reactionsReceived = 0, daysActive = 1)

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = RankViewModel(sessions, stats)

    private fun TestScope.recording(vm: RankViewModel): List<RankEvent> {
        val events = mutableListOf<RankEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun loadingUntilTheFirstUpdateThenLoadedOrEmpty() = runTest {
        val vm = viewModel()
        assertEquals(RankPhase.LOADING, vm.state.value.phase)
        assertEquals(listOf("u1"), stats.subscriptions)

        stats.emit(UserStatsUpdate.Loaded(UserStats.ZERO))
        assertEquals(RankState(phase = RankPhase.EMPTY, stats = UserStats.ZERO, canLink = true), vm.state.value)

        stats.emit(UserStatsUpdate.Loaded(some))
        assertEquals(RankPhase.LOADED, vm.state.value.phase)
        assertEquals(some, vm.state.value.stats)
    }

    @Test
    fun aListenerFailureIsAnErrorAndRetrySubscribesAgain() = runTest {
        val vm = viewModel()
        vm.onAction(RankAction.Retry) // not in Error: ignored
        assertEquals(1, stats.subscriptions.size)

        stats.emit(UserStatsUpdate.Failed)
        assertEquals(RankPhase.ERROR, vm.state.value.phase)
        assertEquals(null, vm.state.value.stats)

        vm.onAction(RankAction.Retry)
        assertEquals(RankPhase.LOADING, vm.state.value.phase)
        assertEquals(listOf("u1", "u1"), stats.subscriptions)
        stats.emit(UserStatsUpdate.Loaded(some))
        assertEquals(RankPhase.LOADED, vm.state.value.phase)
    }

    @Test
    fun aNewUserStartsOverAndASignedOutSessionStopsListening() = runTest {
        val vm = viewModel()
        stats.emit(UserStatsUpdate.Loaded(some))

        sessions.set(SessionState.Active("u2", LINKED, AgeBand.TEEN))
        assertEquals(RankPhase.LOADING, vm.state.value.phase)
        assertFalse(vm.state.value.canLink)
        assertEquals(listOf("u1", "u2"), stats.subscriptions)

        sessions.set(SessionState.SignedOut)
        assertEquals(RankState(), vm.state.value)
        assertEquals(2, stats.subscriptions.size)
    }

    @Test
    fun linkingTheSameUserKeepsTheStatsAndHidesTheCard() = runTest {
        val vm = viewModel()
        val events = recording(vm)
        stats.emit(UserStatsUpdate.Loaded(some))

        vm.onAction(RankAction.LinkGoogle)

        assertEquals(listOf<RankEvent>(RankEvent.Linked), events)
        assertFalse(vm.state.value.canLink)
        assertEquals(RankPhase.LOADED, vm.state.value.phase)
        assertEquals(1, stats.subscriptions.size) // same uid: no resubscribe
    }

    @Test
    fun onlyGuestsSeeTheLinkCardAndLinkedUsersCantStartALink() = runTest {
        sessions.set(SessionState.Active("u1", LINKED, AgeBand.ADULT))
        val vm = viewModel()
        assertFalse(vm.state.value.canLink)
        vm.onAction(RankAction.LinkGoogle)
        assertEquals(0, sessions.linkRequests)
    }

    @Test
    fun linkFailuresAreTypedAndASecondTapWhileLinkingIsIgnored() = runTest {
        val vm = viewModel()
        val events = recording(vm)

        sessions.linkResult = AppResult.Failure(AppError.Conflict)
        vm.onAction(RankAction.LinkGoogle)
        sessions.linkResult = AppResult.Failure(AppError.NetworkUnavailable)
        vm.onAction(RankAction.LinkGoogle)
        sessions.linkResult = AppResult.Success(LinkOutcome.CANCELLED)
        vm.onAction(RankAction.LinkGoogle)
        assertEquals(
            listOf(RankEvent.LinkConflict, RankEvent.ShowMessage(AppError.NetworkUnavailable)),
            events,
        )
        assertTrue(vm.state.value.canLink)

        val gate = CompletableDeferred<Unit>()
        sessions.linkGate = gate
        sessions.linkResult = AppResult.Success(LinkOutcome.LINKED)
        vm.onAction(RankAction.LinkGoogle)
        assertTrue(vm.state.value.linking)
        vm.onAction(RankAction.LinkGoogle)
        assertEquals(4, sessions.linkRequests)
        gate.complete(Unit)
        assertFalse(vm.state.value.linking)
    }
}
