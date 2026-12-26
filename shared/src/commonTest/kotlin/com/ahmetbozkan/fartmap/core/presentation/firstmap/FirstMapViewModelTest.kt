package com.ahmetbozkan.fartmap.core.presentation.firstmap

import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** `09-first-run/screens/first-map.md`: when the hint at 💨 and the stats question show. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class FirstMapViewModelTest {
    private val sessions =
        InMemorySessionRepository(SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
    private val stats = FakeUserStatsRepository()
    private val prefs = FakePreferencesRepository()
    private var now = Instant.fromEpochMilliseconds(0)
    private val clock = object : Clock {
        override fun now() = this@FirstMapViewModelTest.now
    }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(farts: Int? = 0) = FirstMapViewModel(sessions, stats, prefs, clock).also {
        if (farts != null) stats.emit(UserStatsUpdate.Loaded(UserStats.ZERO.copy(fartsLogged = farts)))
    }

    private fun FirstMapViewModel.settle() = onAction(FirstMapAction.SettledChanged(true))

    private fun FirstMapViewModel.arrive() {
        onAction(FirstMapAction.CameraRested)
        settle()
    }

    private fun FirstMapViewModel.lookAtAFart() {
        onAction(FirstMapAction.SettledChanged(false))
        onAction(FirstMapAction.FartOpenChanged(true))
        onAction(FirstMapAction.FartOpenChanged(false))
    }

    private fun FirstMapViewModel.comeBackAfter(minutes: Int) {
        onAction(FirstMapAction.ForegroundChanged(false))
        onAction(FirstMapAction.SettledChanged(false))
        now += minutes.minutes
        onAction(FirstMapAction.ForegroundChanged(true))
        settle()
    }

    private val FirstMapViewModel.hints get() = state.value.showsHint
    private val FirstMapViewModel.asks get() = state.value.asksForStats

    @Test
    fun theHintShowsOnceOnTheSettledMapAndAnyTouchClosesIt() = runTest {
        val vm = viewModel()
        vm.settle()
        assertFalse(vm.hints, "the map isn't there yet")
        vm.arrive()
        assertTrue(vm.hints)
        assertTrue(prefs.mapHintShown)
        assertFalse(vm.asks)

        vm.onAction(FirstMapAction.Touched)
        vm.settle()
        assertFalse(vm.hints)

        val next = viewModel()
        next.arrive()
        assertFalse(next.hints, "once per install")
    }

    @Test
    fun theHintWaitsForTheFartCountAndSkipsPeopleWithFarts() = runTest {
        val vm = viewModel(farts = null)
        vm.arrive()
        assertFalse(vm.hints)
        stats.emit(UserStatsUpdate.Loaded(UserStats.ZERO))
        assertTrue(vm.hints)

        prefs.mapHintShown = false
        val veteran = viewModel(farts = 3)
        veteran.arrive()
        assertFalse(veteran.hints)
    }

    @Test
    fun movingLeavingOrOpeningSomethingEndsTheHint() = runTest {
        for (end in listOf(
            FirstMapAction.CameraRested,
            FirstMapAction.SettledChanged(false),
            FirstMapAction.LogOpened,
            FirstMapAction.FartOpenChanged(true),
        )) {
            prefs.mapHintShown = false
            val vm = viewModel()
            vm.arrive()
            assertTrue(vm.hints)
            vm.onAction(end)
            assertFalse(vm.hints, "$end")
        }
    }

    @Test
    fun aFartOrTheLogOpenedFirstMakesTheHintUnnecessary() = runTest {
        for (first in listOf(FirstMapAction.LogOpened, FirstMapAction.FartOpenChanged(true))) {
            prefs.mapHintShown = false
            val vm = viewModel()
            vm.onAction(first)
            assertTrue(prefs.mapHintShown)
            vm.arrive()
            assertFalse(vm.hints, "$first")
        }
    }

    @Test
    fun theIdleNudgeIsHeldInTheFirstSessionTheHintsSessionAndWhileTheQuestionIsDue() = runTest {
        prefs.consent.value = TelemetryConsent.GRANTED
        assertTrue(viewModel().state.value.holdsIdleNudge, "the first session")
        val vm = viewModel()
        assertFalse(vm.state.value.holdsIdleNudge)
        vm.arrive()
        assertTrue(vm.state.value.holdsIdleNudge, "the hint showed")

        prefs.consent.value = TelemetryConsent.UNDECIDED
        val asking = viewModel(farts = 1)
        assertTrue(asking.state.value.holdsIdleNudge)
        asking.settle()
        asking.onAction(FirstMapAction.AnswerStats(granted = false))
        assertFalse(asking.state.value.holdsIdleNudge)
    }

    @Test
    fun theQuestionComesAfterAClosedFartButNotOnArrival() = runTest {
        val vm = viewModel(farts = 1)
        vm.arrive()
        assertFalse(vm.asks)

        vm.lookAtAFart()
        assertFalse(vm.asks, "not before the map has settled")
        vm.settle()
        assertTrue(vm.asks)
    }

    @Test
    fun afterALogTheStarterPackPushesItToNextTime() = runTest {
        val vm = viewModel(farts = 1)
        vm.onAction(FirstMapAction.Logged)
        vm.onAction(FirstMapAction.StarterOffered)
        vm.settle()
        assertFalse(vm.asks)
        vm.comeBackAfter(minutes = 29)
        assertFalse(vm.asks)
        vm.comeBackAfter(minutes = 30)
        assertTrue(vm.asks)
    }

    @Test
    fun afterALogWithNoStarterPackDueItComesAtOnce() = runTest {
        val vm = viewModel(farts = 1)
        vm.onAction(FirstMapAction.Logged)
        vm.settle()
        assertTrue(vm.asks)
    }

    @Test
    fun nextTimeItComesWithoutAnyLookAround() = runTest {
        viewModel(farts = 1)
        val vm = viewModel(farts = 1)
        vm.settle()
        assertTrue(vm.asks, "a fresh start")
    }

    @Test
    fun itNeverComesTogetherWithTheHint() = runTest {
        prefs.mapVisited = true
        val vm = viewModel()
        vm.arrive()
        assertTrue(vm.hints)
        assertFalse(vm.asks)
        vm.onAction(FirstMapAction.SettledChanged(false))
        vm.settle()
        assertTrue(vm.asks)
        assertFalse(vm.hints)
    }

    @Test
    fun theTouchThatEndsTheHintNeverBringsTheQuestionUp() = runTest {
        for (touch in listOf(
            FirstMapAction.Touched,
            FirstMapAction.LogOpened,
            FirstMapAction.FartOpenChanged(true),
            FirstMapAction.CameraRested,
        )) {
            prefs.mapVisited = true
            prefs.mapHintShown = false
            val vm = viewModel()
            vm.arrive()
            assertTrue(vm.hints)
            vm.onAction(touch)
            assertFalse(vm.hints, "$touch")
            assertFalse(vm.asks, "$touch")
            assertTrue(vm.state.value.isStatsDue, "$touch: it still comes later")
        }
    }

    @Test
    fun itOnlyComesWhileUndecided() = runTest {
        prefs.mapVisited = true
        for (consent in TelemetryConsent.entries) {
            prefs.consent.value = consent
            val vm = viewModel(farts = 1)
            vm.settle()
            assertEquals(consent == TelemetryConsent.UNDECIDED, vm.asks, "$consent")
        }
    }

    @Test
    fun theAnswerIsStoredAndNothingIsStoredBefore() = runTest {
        prefs.mapVisited = true
        for ((granted, stored) in listOf(true to TelemetryConsent.GRANTED, false to TelemetryConsent.DENIED)) {
            prefs.consent.value = TelemetryConsent.UNDECIDED
            val vm = viewModel(farts = 1)
            vm.onAction(FirstMapAction.AnswerStats(granted))
            assertEquals(TelemetryConsent.UNDECIDED, prefs.consent.value, "nothing was asked yet")
            vm.settle()

            vm.onAction(FirstMapAction.AnswerStats(granted))
            assertEquals(stored, prefs.consent.value)
            assertFalse(vm.asks)
        }
    }

    @Test
    fun aFailedWriteSaysSoAndDoesNotAskAgainInThisSession() = runTest {
        prefs.mapVisited = true
        prefs.consentWriteFails = true
        val vm = viewModel(farts = 1)
        vm.settle()
        vm.onAction(FirstMapAction.AnswerStats(granted = true))
        vm.onAction(FirstMapAction.AnswerStats(granted = true))

        assertEquals(FirstMapEvent.SaveFailed(AppError.Unknown), vm.events.first())
        assertEquals(1, prefs.consentWrites)
        vm.settle()
        assertFalse(vm.asks)
        assertEquals(TelemetryConsent.UNDECIDED, prefs.consent.value)
    }
}
