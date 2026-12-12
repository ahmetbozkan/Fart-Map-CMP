package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.profile.AVATAR_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.write.PendingWriteMonitor
import com.ahmetbozkan.fartmap.core.domain.write.WriteRejected
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPromptMarker
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * STORY-01-04-02 acceptance 11 (fart rejections are surfaced, others stay log-only) and STORY-01-04-06 (the one-time
 * account-link nudge).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainShellViewModelTest {
    private val rejections = Channel<WriteRejected>(Channel.UNLIMITED)
    private val monitor = object : PendingWriteMonitor {
        override val rejections: Flow<WriteRejected> = this@MainShellViewModelTest.rejections.receiveAsFlow()
    }
    private val guest = SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(guest)

    // Consent already answered, so the nudge tests below see no consent prompt; the consent tests reset it.
    private val prefs = FakePreferencesRepository().apply { consent.value = TelemetryConsent.GRANTED }
    private val notifications = FakeNotificationPermissionProvider()
    private val prompted = FakeNotificationPromptMarker()
    private val tracked = mutableListOf<AnalyticsEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() =
        MainShellViewModel(monitor, sessions, prefs, notifications, prompted, AnalyticsTracker { tracked += it })

    private fun TestScope.collect(vm: MainShellViewModel): List<MainShellEvent> {
        val events = mutableListOf<MainShellEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    @Test
    fun onlyFartAndAvatarRejectionsReachTheUser() = runTest {
        val vm = viewModel()
        val events = collect(vm)

        rejections.send(WriteRejected("profile.create", AppError.PermissionDenied))
        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied))
        rejections.send(WriteRejected(AVATAR_WRITE_OP, AppError.PermissionDenied))
        rejections.send(WriteRejected("block.delete", AppError.PermissionDenied))

        assertEquals(listOf(MainShellEvent.FartRejected, MainShellEvent.AvatarRejected), events)
    }

    @Test
    fun nudgeShowsOnceForAGuestAfterAnOnlineLog() = runTest {
        val vm = viewModel()

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(LinkNudge.VISIBLE, vm.state.value.linkNudge)
        assertEquals(
            listOf<AnalyticsEvent>(AnalyticsEvent.AccountLinkPrompted(AnalyticsEvent.LinkProvider.GOOGLE)),
            tracked,
        )

        vm.onAction(MainShellAction.DismissLinkNudge)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertEquals(1, tracked.size)
    }

    @Test
    fun aConsumedKeyShowsNothingAfterARestart() = runTest {
        prefs.nudgeConsumed = true

        val vm = viewModel()
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun otherSessionStatesNeverShowOrConsume() = runTest {
        val states = listOf(
            SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT),
            SessionState.NeedsAgeBand(SessionState.Kind.ANONYMOUS),
            SessionState.SignedOut,
            SessionState.Loading,
        )
        for (state in states) {
            sessions.set(state)
            val vm = viewModel()
            vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
            assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge, "state $state")
        }
        assertFalse(prefs.nudgeConsumed)
    }

    @Test
    fun anOfflineLogDoesNotSpendTheNudge() = runTest {
        val vm = viewModel()

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = true))
        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertEquals(false, prefs.nudgeConsumed)

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        assertEquals(LinkNudge.VISIBLE, vm.state.value.linkNudge)
    }

    @Test
    fun acceptingLinksOnceAndReportsSuccess() = runTest {
        val vm = viewModel()
        val events = collect(vm)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        val gate = CompletableDeferred<Unit>()
        sessions.linkGate = gate

        vm.onAction(MainShellAction.AcceptLinkNudge)
        assertEquals(LinkNudge.LINKING, vm.state.value.linkNudge)
        vm.onAction(MainShellAction.AcceptLinkNudge)
        gate.complete(Unit)

        assertEquals(1, sessions.linkRequests)
        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertEquals(listOf<MainShellEvent>(MainShellEvent.LinkNudgeLinked), events)
        assertEquals(AnalyticsEvent.AccountLinked(AnalyticsEvent.LinkProvider.GOOGLE), tracked.last())
    }

    @Test
    fun aCancelledSheetIsSilentAndTheNudgeStaysGone() = runTest {
        val vm = viewModel()
        val events = collect(vm)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        sessions.linkResult = AppResult.Success(LinkOutcome.CANCELLED)

        vm.onAction(MainShellAction.AcceptLinkNudge)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertTrue(events.isEmpty())
        assertEquals(1, tracked.size, "only the prompt was tracked")
    }

    private fun TestScope.failedLink(error: AppError, expected: MainShellEvent) {
        val vm = viewModel()
        val events = collect(vm)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        sessions.linkResult = AppResult.Failure(error)

        vm.onAction(MainShellAction.AcceptLinkNudge)
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(listOf(expected), events)
        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge, "never re-shown")
    }

    @Test
    fun aConflictIsATypedEventAndTheNudgeStaysGone() = runTest {
        failedLink(AppError.Conflict, MainShellEvent.LinkNudgeConflict)
    }

    @Test
    fun anotherFailureIsATypedEventAndTheNudgeStaysGone() = runTest {
        failedLink(AppError.Unknown, MainShellEvent.LinkNudgeFailed(AppError.Unknown))
    }

    @Test
    fun aSessionThatLeavesGuestWhileTheKeyIsBeingSpentShowsNothing() = runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        prefs.nudgeGate = gate

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        sessions.set(SessionState.SignedOut)
        gate.complete(Unit)

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun dismissingHidesWithoutLinking() = runTest {
        val vm = viewModel()
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        vm.onAction(MainShellAction.DismissLinkNudge)

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertEquals(0, sessions.linkRequests)
    }

    @Test
    fun aSessionThatLeavesGuestHidesTheNudgeAndBlocksAccept() = runTest {
        val vm = viewModel()
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        sessions.set(SessionState.SignedOut)
        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)

        vm.onAction(MainShellAction.AcceptLinkNudge)
        assertEquals(0, sessions.linkRequests)
    }

    // STORY-01-06-06 acceptance 5: the telemetry consent prompt.

    @Test
    fun theConsentPromptShowsOnlyWhileUndecided() = runTest {
        for (consent in TelemetryConsent.entries) {
            prefs.consent.value = consent
            val vm = viewModel()
            assertEquals(consent == TelemetryConsent.UNDECIDED, vm.state.value.consentPrompt, "consent $consent")
        }
    }

    @Test
    fun acceptingStoresGrantedAndDecliningStoresDenied() = runTest {
        for ((granted, expected) in listOf(true to TelemetryConsent.GRANTED, false to TelemetryConsent.DENIED)) {
            prefs.consent.value = TelemetryConsent.UNDECIDED
            val vm = viewModel()

            vm.onAction(MainShellAction.AnswerConsent(granted))

            assertEquals(expected, prefs.consent.value)
            assertFalse(vm.state.value.consentPrompt)
        }
        assertTrue(tracked.isEmpty(), "the answer itself is never tracked")
    }

    @Test
    fun aFailedConsentWriteHidesThePromptForTheSessionAndShowsTheError() = runTest {
        prefs.consent.value = TelemetryConsent.UNDECIDED
        prefs.consentWriteFails = true
        val vm = viewModel()
        val events = collect(vm)

        vm.onAction(MainShellAction.AnswerConsent(granted = true))
        vm.onAction(MainShellAction.AnswerConsent(granted = true))

        assertFalse(vm.state.value.consentPrompt)
        assertEquals(TelemetryConsent.UNDECIDED, prefs.consent.value)
        assertEquals(1, prefs.consentWrites, "a hidden prompt can't be answered twice")
        assertEquals(listOf<MainShellEvent>(MainShellEvent.ConsentSaveFailed(AppError.Unknown)), events)
    }

    @Test
    fun whileTheConsentPromptShowsAHandOffKeepsTheNudgeForLater() = runTest {
        prefs.consent.value = TelemetryConsent.UNDECIDED
        val vm = viewModel()

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertFalse(prefs.nudgeConsumed)
        assertTrue(tracked.isEmpty())

        vm.onAction(MainShellAction.AnswerConsent(granted = false))
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))

        assertTrue(vm.state.value.showLinkNudge)
        assertEquals(1, tracked.size)
    }

    @Test
    fun aConsentPromptThatAppearsWhileTheKeyIsBeingSpentTracksNothing() = runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        prefs.nudgeGate = gate

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        prefs.consent.value = TelemetryConsent.UNDECIDED
        gate.complete(Unit)

        assertTrue(vm.state.value.consentPrompt)
        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun aHandOffBeforeTheConsentIsReadKeepsTheNudgeForLater() = runTest {
        val gate = CompletableDeferred<Unit>()
        prefs.consentGate = gate
        val vm = viewModel()

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        gate.complete(Unit)

        assertEquals(LinkNudge.HIDDEN, vm.state.value.linkNudge)
        assertFalse(prefs.nudgeConsumed)
        assertTrue(tracked.isEmpty())

        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        assertTrue(vm.state.value.showLinkNudge)
    }

    @Test
    fun aVisibleNudgeWaitsBehindALaterConsentPrompt() = runTest {
        val vm = viewModel()
        vm.onAction(MainShellAction.LogHandedOff(queuedOffline = false))
        assertTrue(vm.state.value.showLinkNudge)

        prefs.consent.value = TelemetryConsent.UNDECIDED
        assertTrue(vm.state.value.consentPrompt)
        assertFalse(vm.state.value.showLinkNudge)

        vm.onAction(MainShellAction.AnswerConsent(granted = true))
        assertTrue(vm.state.value.showLinkNudge)
    }

    // STORY-01-08-01: the notification soft-ask.

    private fun askableViewModel(kind: SessionState.Kind = SessionState.Kind.LINKED): MainShellViewModel {
        sessions.set(SessionState.Active("u1", kind, AgeBand.ADULT))
        notifications.status = NotificationPermission.ASKABLE
        return viewModel()
    }

    private fun MainShellViewModel.handOff(queuedOffline: Boolean = false) =
        onAction(MainShellAction.LogHandedOff(queuedOffline))

    private fun assertSoftAskShownOnce(vm: MainShellViewModel) {
        assertTrue(vm.state.value.showNotificationPrompt)
        assertTrue(prompted.consumed)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.NotificationPermissionPrompted), tracked)
    }

    @Test
    fun theSoftAskShowsAfterAnOnlineLog() = runTest {
        val vm = askableViewModel()

        vm.handOff()

        assertSoftAskShownOnce(vm)
    }

    @Test
    fun theSoftAskShowsAfterAnOfflineLog() = runTest {
        val vm = askableViewModel()

        vm.handOff(queuedOffline = true)

        assertSoftAskShownOnce(vm)
    }

    @Test
    fun aGuestsOfflineLogShowsTheSoftAskAndKeepsTheNudge() = runTest {
        val vm = askableViewModel(SessionState.Kind.ANONYMOUS)

        vm.handOff(queuedOffline = true)

        assertSoftAskShownOnce(vm)
        assertFalse(prefs.nudgeConsumed)
    }

    @Test
    fun pingMeAsksTheOsAndTracksItsDecision() = runTest {
        for (granted in listOf(true, false)) {
            prompted.consumed = false
            notifications.grantOnRequest = granted
            val gate = CompletableDeferred<Unit>()
            notifications.requestGate = gate
            val vm = askableViewModel()
            vm.handOff()

            vm.onAction(MainShellAction.AcceptNotificationPrompt)
            assertEquals(NotificationPrompt.ASKING, vm.state.value.notificationPrompt)
            assertFalse(vm.state.value.showNotificationPrompt)
            gate.complete(Unit)

            assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
            assertEquals(AnalyticsEvent.NotificationPermissionResult(granted), tracked.last())
        }
        assertEquals(2, notifications.requests)
    }

    @Test
    fun pingMeTwiceAsksOnce() = runTest {
        notifications.requestGate = CompletableDeferred()
        val vm = askableViewModel()
        vm.handOff()

        vm.onAction(MainShellAction.AcceptNotificationPrompt)
        vm.onAction(MainShellAction.AcceptNotificationPrompt)
        vm.onAction(MainShellAction.DismissNotificationPrompt)

        assertEquals(1, notifications.requests)
        assertEquals(NotificationPrompt.ASKING, vm.state.value.notificationPrompt)
    }

    @Test
    fun notNowLeavesTheOsPromptUnused() = runTest {
        val vm = askableViewModel()
        vm.handOff()

        vm.onAction(MainShellAction.DismissNotificationPrompt)

        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertEquals(AnalyticsEvent.NotificationPermissionResult(granted = false), tracked.last())
        assertEquals(0, notifications.requests)
    }

    @Test
    fun theSoftAskShowsOncePerInstall() = runTest {
        val vm = askableViewModel()
        vm.handOff()
        vm.onAction(MainShellAction.DismissNotificationPrompt)

        vm.handOff()
        sessions.set(SessionState.SignedOut)
        prefs.clearUserScoped()
        sessions.set(SessionState.Active("u2", SessionState.Kind.LINKED, AgeBand.ADULT))
        vm.handOff()

        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertEquals(1, tracked.count { it == AnalyticsEvent.NotificationPermissionPrompted })
    }

    @Test
    fun theLinkNudgeGoesFirstAndTheSoftAskFollowsOnTheNextHandOff() = runTest {
        val vm = askableViewModel(SessionState.Kind.ANONYMOUS)

        vm.handOff()
        assertEquals(LinkNudge.VISIBLE, vm.state.value.linkNudge)
        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertFalse(prompted.consumed)

        vm.onAction(MainShellAction.DismissLinkNudge)
        vm.handOff()

        assertTrue(vm.state.value.showNotificationPrompt)
    }

    @Test
    fun noSoftAskWhileTheConsentPromptShows() = runTest {
        prefs.consent.value = TelemetryConsent.UNDECIDED
        val vm = askableViewModel()

        vm.handOff()

        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertEquals(0, prompted.calls)
    }

    @Test
    fun noSoftAskBeforeTheConsentIsRead() = runTest {
        val gate = CompletableDeferred<Unit>()
        prefs.consentGate = gate
        val vm = askableViewModel()

        vm.handOff()
        gate.complete(Unit)

        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertEquals(0, prompted.calls)
    }

    @Test
    fun aConsentPromptThatAppearsWhileTheSoftAskKeyIsBeingSpentTracksNothing() = runTest {
        val gate = CompletableDeferred<Unit>()
        prompted.gate = gate
        val vm = askableViewModel()

        vm.handOff()
        prefs.consent.value = TelemetryConsent.UNDECIDED
        gate.complete(Unit)

        assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun nothingToAskShowsNothingAndKeepsTheKey() = runTest {
        for (status in listOf(NotificationPermission.GRANTED, NotificationPermission.BLOCKED)) {
            val vm = askableViewModel()
            notifications.status = status

            vm.handOff()

            assertEquals(NotificationPrompt.HIDDEN, vm.state.value.notificationPrompt, "status $status")
        }
        assertEquals(0, prompted.calls)
        assertTrue(tracked.isEmpty())
    }

    // ---- idle nudge (ADR-0031, explore-map app-shell) ----

    /** The view model on this test's clock, so `delay` follows [advanceTimeBy]. */
    private fun TestScope.idleViewModel(): MainShellViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return viewModel().also { runCurrent() }
    }

    private fun TestScope.wait(seconds: Int) {
        advanceTimeBy(seconds.seconds)
        runCurrent()
    }

    @Test
    fun idleNudgeShowsAfterTheDelayOnTheMapTab() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))

        wait(19)
        assertFalse(vm.state.value.showIdleNudge)
        wait(1)
        assertTrue(vm.state.value.showIdleNudge)
    }

    @Test
    fun mapActivityRestartsTheIdleClock() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))

        wait(15)
        vm.onAction(MainShellAction.MapActivity)
        wait(15)
        assertFalse(vm.state.value.showIdleNudge)
        wait(5)
        assertTrue(vm.state.value.showIdleNudge)
    }

    @Test
    fun idleNudgeNeverShowsOffTheMapTab() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))
        wait(10)
        vm.onAction(MainShellAction.MapTabVisible(false))

        wait(60)
        assertEquals(IdleNudge.WAITING, vm.state.value.idleNudge)
    }

    @Test
    fun idleNudgeShowsOncePerSession() = runTest {
        for (end in listOf(
            MainShellAction.DismissIdleNudge,
            MainShellAction.MapActivity,
            MainShellAction.MapTabVisible(false),
        )) {
            val vm = idleViewModel()
            vm.onAction(MainShellAction.MapTabVisible(true))
            wait(20)
            assertTrue(vm.state.value.showIdleNudge)

            vm.onAction(end)
            vm.onAction(MainShellAction.MapTabVisible(true))
            wait(120)
            assertEquals(IdleNudge.DONE, vm.state.value.idleNudge, "after $end")
        }
    }

    @Test
    fun idleNudgeStaysHiddenUnderTheConsentDialog() = runTest {
        prefs.consent.value = TelemetryConsent.UNDECIDED
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))
        wait(20)

        assertTrue(vm.state.value.consentPrompt)
        assertFalse(vm.state.value.showIdleNudge)
    }

    @Test
    fun logFartBeforeTheNudgeShowedKeepsItForLater() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))
        wait(5)
        vm.onAction(MainShellAction.DismissIdleNudge)
        vm.onAction(MainShellAction.MapTabVisible(false))
        vm.onAction(MainShellAction.MapTabVisible(true))

        wait(20)
        assertTrue(vm.state.value.showIdleNudge)
    }

    @Test
    fun aCameraRestNeverEndsAShowingNudge() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))
        wait(20)

        vm.onAction(MainShellAction.MapCameraIdle)
        assertTrue(vm.state.value.showIdleNudge)
    }

    @Test
    fun aCameraRestRestartsAWaitingClock() = runTest {
        val vm = idleViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))
        wait(15)
        vm.onAction(MainShellAction.MapCameraIdle)

        wait(15)
        assertFalse(vm.state.value.showIdleNudge)
        wait(5)
        assertTrue(vm.state.value.showIdleNudge)
    }
}
