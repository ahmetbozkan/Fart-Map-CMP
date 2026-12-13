package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeReactionRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class ReactionsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val repository = FakeReactionRepository()
    private val logs = mutableListOf<LogRecord>()
    private val signedIn = InMemorySessionRepository(
        SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT),
    )

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private val tracked = mutableListOf<AnalyticsEvent>()

    private fun viewModel(isOwnFart: Boolean = false) = ReactionsViewModel(
        fartId = "fart-1",
        isOwnFart = isOwnFart,
        repository = repository,
        sessions = signedIn,
        analytics = { tracked += it },
        logger = Logger(sinks = listOf(LogSink { logs += it })),
    )

    /** `reaction_given` / `reaction_removed` (Observability §11): a replace counts as given; never ids. */
    @Test
    fun eachAcceptedTapIsTrackedWithTypeAndOwnership() {
        val vm = viewModel(isOwnFart = true)

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))
        vm.onAction(ReactionsAction.Toggle(ReactionType.TOXIC))
        vm.onAction(ReactionsAction.Toggle(ReactionType.TOXIC))

        assertEquals(
            listOf<AnalyticsEvent>(
                AnalyticsEvent.ReactionGiven(ReactionType.DEAD, isOwnFart = true),
                AnalyticsEvent.ReactionGiven(ReactionType.TOXIC, isOwnFart = true),
                AnalyticsEvent.ReactionRemoved(ReactionType.TOXIC, isOwnFart = true),
            ),
            tracked,
        )
        assertEquals(mapOf<String, Any>("type" to "toxic", "is_own_fart" to true), tracked.last().params)
    }

    @Test
    fun aRejectedTapIsNotTracked() {
        repository.result = AppResult.Failure(AppError.PermissionDenied)
        val vm = viewModel()

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))

        assertEquals(emptyList(), tracked)
    }

    @Test
    fun aTapSelectsTheReactionAtOnceAndSendsIt() {
        val vm = viewModel()

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))

        assertEquals(ReactionType.DEAD, vm.state.value.own)
        assertEquals(listOf<Pair<String, ReactionType?>>("fart-1" to ReactionType.DEAD), repository.writes)
    }

    @Test
    fun tappingTheActiveReactionRemovesIt() {
        repository.observe(ReactionType.DEAD)
        val vm = viewModel()

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))

        assertNull(vm.state.value.own)
        assertEquals(listOf<Pair<String, ReactionType?>>("fart-1" to null), repository.writes)
    }

    @Test
    fun tappingAnotherReactionReplacesTheActiveOneWithOneWrite() {
        repository.observe(ReactionType.DEAD)
        val vm = viewModel()

        vm.onAction(ReactionsAction.Toggle(ReactionType.LEGEND))

        assertEquals(ReactionType.LEGEND, vm.state.value.own)
        assertEquals(listOf<Pair<String, ReactionType?>>("fart-1" to ReactionType.LEGEND), repository.writes)
    }

    @Test
    fun theObservedReactionConfirmsOrRollsBackTheOptimisticOne() {
        val vm = viewModel()
        vm.onAction(ReactionsAction.Toggle(ReactionType.RIP))
        assertEquals(ReactionType.RIP, vm.state.value.own)

        // The server (or cache) confirms the write, then a later rejection reverts it: the observed value wins again.
        repository.observe(ReactionType.RIP)
        assertEquals(ReactionType.RIP, vm.state.value.own)
        repository.observe(null)

        assertNull(vm.state.value.own)
        assertEquals(emptyList<String>(), logs.map { it.eventName })
    }

    @Test
    fun aWriteRejectedBeforeItIsSentRestoresThePreviousValueAndLogsIt() {
        repository.observe(ReactionType.TOXIC)
        repository.result = AppResult.Failure(AppError.ValidationFailed("fart_id"))
        val vm = viewModel()

        vm.onAction(ReactionsAction.Toggle(ReactionType.SMELLED))

        assertEquals(ReactionType.TOXIC, vm.state.value.own)
        assertEquals(listOf("reaction_rejected_locally"), logs.map { it.eventName })
    }

    @Test
    fun aFailedReadIgnoresTapsRatherThanGuessingRemoveOrReplace() {
        repository.observe(ReactionType.DEAD)
        val vm = viewModel()
        repository.observeFailure()
        assertFalse(vm.state.value.isKnown)

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))

        assertEquals(emptyList<Pair<String, ReactionType?>>(), repository.writes)
        assertFalse(vm.state.value.isKnown)
    }

    @Test
    fun signedOutTapsAreIgnored() {
        val vm = ReactionsViewModel(
            fartId = "fart-1",
            isOwnFart = false,
            repository = repository,
            sessions = InMemorySessionRepository(SessionState.SignedOut),
            analytics = { tracked += it },
            logger = Logger(sinks = listOf(LogSink { logs += it })),
        )

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))

        assertNull(vm.state.value.own)
        assertEquals(emptyList<Pair<String, ReactionType?>>(), repository.writes)
    }

    @Test
    fun countsMoveAtOnceThenFollowTheServer() {
        repository.observe(ReactionType.DEAD)
        val vm = viewModel()
        val before = mapOf(ReactionType.DEAD to 3)
        vm.onAction(ReactionsAction.CountsChanged(before))

        vm.onAction(ReactionsAction.Toggle(ReactionType.LEGEND))
        // The local write shows in the listener at once; the counter trigger hasn't run yet.
        repository.observe(ReactionType.LEGEND)

        assertEquals(mapOf(ReactionType.DEAD to 2, ReactionType.LEGEND to 1), vm.state.value.applyTo(before))

        val after = mapOf(ReactionType.DEAD to 2, ReactionType.LEGEND to 1)
        vm.onAction(ReactionsAction.CountsChanged(after))

        assertFalse(vm.state.value.catchingUp)
        assertEquals(after, vm.state.value.applyTo(after))
    }

    @Test
    fun takingAReactionBackLowersItsCountAtOnce() {
        repository.observe(ReactionType.TOXIC)
        val vm = viewModel()
        val counts = mapOf(ReactionType.TOXIC to 1)
        vm.onAction(ReactionsAction.CountsChanged(counts))

        vm.onAction(ReactionsAction.Toggle(ReactionType.TOXIC))

        assertEquals(mapOf(ReactionType.TOXIC to 0), vm.state.value.applyTo(counts))
    }

    @Test
    fun withNoPendingChangeTheServerCountsShowAsTheyAre() {
        repository.observe(ReactionType.RIP)
        val vm = viewModel()
        val counts = mapOf(ReactionType.RIP to 5)
        vm.onAction(ReactionsAction.CountsChanged(counts))

        assertEquals(counts, vm.state.value.applyTo(counts))
    }

    @Test
    fun quickSuccessiveTapsFollowEachCounterRun() {
        val vm = viewModel()
        val start = emptyMap<ReactionType, Int>()
        vm.onAction(ReactionsAction.CountsChanged(start))

        vm.onAction(ReactionsAction.Toggle(ReactionType.DEAD))
        vm.onAction(ReactionsAction.Toggle(ReactionType.LEGEND))
        assertEquals(mapOf(ReactionType.LEGEND to 1), vm.state.value.applyTo(start))

        // The counter has run for DEAD only: the shown counts still lead with LEGEND, not jump back to DEAD.
        val afterFirst = mapOf(ReactionType.DEAD to 1)
        vm.onAction(ReactionsAction.CountsChanged(afterFirst))
        assertEquals(mapOf(ReactionType.DEAD to 0, ReactionType.LEGEND to 1), vm.state.value.applyTo(afterFirst))

        val afterSecond = mapOf(ReactionType.DEAD to 0, ReactionType.LEGEND to 1)
        vm.onAction(ReactionsAction.CountsChanged(afterSecond))
        assertFalse(vm.state.value.catchingUp)
        assertEquals(afterSecond, vm.state.value.applyTo(afterSecond))
    }

    @Test
    fun countsThatNeverMoveFallBackToTheServerAfterTheTimeout() = runTest(dispatcher) {
        val vm = viewModel()
        val counts = mapOf(ReactionType.RIP to 2)
        vm.onAction(ReactionsAction.CountsChanged(counts))
        vm.onAction(ReactionsAction.Toggle(ReactionType.RIP))
        assertEquals(mapOf(ReactionType.RIP to 3), vm.state.value.applyTo(counts))

        advanceTimeBy(9_000)

        assertFalse(vm.state.value.catchingUp)
        assertEquals(counts, vm.state.value.applyTo(counts))
    }

    @Test
    fun aRejectedTapShowsNoPendingCount() {
        repository.result = AppResult.Failure(AppError.PermissionDenied)
        val vm = viewModel()
        val counts = mapOf(ReactionType.TOXIC to 1)
        vm.onAction(ReactionsAction.CountsChanged(counts))

        vm.onAction(ReactionsAction.Toggle(ReactionType.TOXIC))

        assertFalse(vm.state.value.catchingUp)
        assertEquals(counts, vm.state.value.applyTo(counts))
    }
}
