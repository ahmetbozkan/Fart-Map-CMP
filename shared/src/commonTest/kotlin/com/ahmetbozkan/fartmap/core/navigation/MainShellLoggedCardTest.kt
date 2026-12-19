package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.domain.write.PendingWriteMonitor
import com.ahmetbozkan.fartmap.core.domain.write.WriteRejected
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPromptMarker
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.feature.logfart.domain.LogDraft
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Log-fart chunk 5: the logged card, its lines and lifetime, and a refused log coming back as the draft. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainShellLoggedCardTest {
    private val rejections = Channel<WriteRejected>(Channel.UNLIMITED)
    private val monitor = object : PendingWriteMonitor {
        override val rejections: Flow<WriteRejected> = this@MainShellLoggedCardTest.rejections.receiveAsFlow()
    }
    private val guest = SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(guest)

    // Consent already answered, so the nudge tests below see no consent prompt; the consent tests reset it.
    private val prefs = FakePreferencesRepository().apply { consent.value = TelemetryConsent.GRANTED }
    private val notifications = FakeNotificationPermissionProvider()
    private val prompted = FakeNotificationPromptMarker()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val drafts = FakeLogDraftRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val stats = FakeUserStatsRepository()

    private fun viewModel() = MainShellViewModel(
        monitor,
        sessions,
        prefs,
        notifications,
        prompted,
        AnalyticsTracker { tracked += it },
        drafts,
        stats,
    )

    private fun logged(id: String = "f1", offline: Boolean = false) = LoggedFart(
        fartId = id,
        publicLat = 41.0,
        publicLng = 29.0,
        visibility = VisibilityMode.PUBLIC,
        queuedOffline = offline,
        avatarId = "avatar_free_bean",
        flavorStep = 3,
    )

    /** A hand-off, then past the 1.5 s before a question grows out of the card. */
    private fun TestScope.handOff(vm: MainShellViewModel, offline: Boolean = false, id: String = "f1") {
        // The card lives on the Map tab, and its questions only grow there.
        vm.onAction(MainShellAction.MapTabVisible(true))
        vm.onAction(MainShellAction.LogHandedOff(logged(id, offline)))
        advanceTimeBy(QUESTION_WAIT)
        runCurrent()
    }

    private fun TestScope.collect(vm: MainShellViewModel): List<MainShellEvent> {
        val events = mutableListOf<MainShellEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private fun askableViewModel(kind: SessionState.Kind = SessionState.Kind.LINKED): MainShellViewModel {
        sessions.set(SessionState.Active("u1", kind, AgeBand.ADULT))
        notifications.status = NotificationPermission.ASKABLE
        return viewModel()
    }

    @Test
    fun theFirstLogShowsTheSignatureLineThenPoolLinesNeverTwiceInARow() = runTest {
        val vm = viewModel()
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))

        handOff(vm)
        assertEquals(LoggedConfirmation.FIRST_LINE, vm.state.value.confirmation?.line)

        var previous = -1
        repeat(20) {
            handOff(vm)
            val line = checkNotNull(vm.state.value.confirmation).line
            assertTrue(line in 1..LoggedConfirmation.LINE_POOL_SIZE, "line $line")
            assertTrue(line != previous, "never the same line twice in a row")
            previous = line
        }
    }

    @Test
    fun aCardWithoutAQuestionFadesAfterFiveSeconds() = runTest {
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val vm = viewModel()

        handOff(vm)
        advanceTimeBy(AFTER_QUESTION_TO_FADE - 1.milliseconds)
        runCurrent()
        assertTrue(vm.state.value.confirmation != null)

        advanceTimeBy(2.milliseconds)
        runCurrent()
        assertEquals(null, vm.state.value.confirmation)
    }

    @Test
    fun theQuestionWaitsForTheCardAndThenStays() = runTest {
        val vm = askableViewModel()
        vm.onAction(MainShellAction.MapTabVisible(true))

        vm.onAction(MainShellAction.LogHandedOff(logged()))
        advanceTimeBy(QUESTION_WAIT - 200.milliseconds)
        runCurrent()
        assertFalse(vm.state.value.showNotificationPrompt)
        assertEquals(0, prompted.calls)

        advanceTimeBy(1.seconds)
        runCurrent()
        assertTrue(vm.state.value.showNotificationPrompt)

        advanceTimeBy(30.seconds)
        runCurrent()
        assertTrue(vm.state.value.showNotificationPrompt, "a question never fades")
    }

    @Test
    fun dismissingTheCardBeforeTheQuestionSpendsNothing() = runTest {
        val vm = askableViewModel(SessionState.Kind.ANONYMOUS)

        vm.onAction(MainShellAction.LogHandedOff(logged()))
        vm.onAction(MainShellAction.DismissConfirmation)
        advanceTimeBy(10.seconds)
        runCurrent()

        assertEquals(null, vm.state.value.confirmation)
        assertEquals(0, prompted.calls)
        assertFalse(prefs.nudgeConsumed)
        assertTrue(tracked.isEmpty())
    }

    @Test
    fun viewOpensTheFartAndClosesTheCardCountingAsNotNow() = runTest {
        val vm = askableViewModel()
        val events = collect(vm)
        handOff(vm, id = "f9")

        vm.onAction(MainShellAction.ViewLogged)

        assertEquals(listOf<MainShellEvent>(MainShellEvent.OpenLogged("f9")), events)
        assertEquals(null, vm.state.value.confirmation)
        assertEquals(AnalyticsEvent.NotificationPermissionResult(granted = false), tracked.last())
    }

    @Test
    fun aRefusedLogComesBackAsTheDraftWhenItsCopyIsKept() = runTest {
        val vm = viewModel()
        val events = collect(vm)
        drafts.sent = "f1" to draft()

        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f1"))

        assertEquals(listOf<MainShellEvent>(MainShellEvent.FartRejectedRestored), events)
        assertEquals(draft(), drafts.stored)
    }

    @Test
    fun aRefusedLogWithoutItsCopyOrOverADraftIsJustReported() = runTest {
        val vm = viewModel()
        val events = collect(vm)
        drafts.sent = "f2" to draft()
        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f1"))
        advanceTimeBy(2.seconds)
        runCurrent()

        drafts.sent = "f3" to draft()
        drafts.stored = draft().copy(description = "newer")
        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f3"))
        advanceTimeBy(2.seconds)
        runCurrent()

        assertEquals(listOf(MainShellEvent.FartRejected, MainShellEvent.FartRejected), events)
        assertEquals("newer", drafts.stored?.description)
    }

    @Test
    fun aRefusedLogClosesItsCard() = runTest {
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val vm = viewModel()
        handOff(vm, id = "f1")

        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f1"))

        assertEquals(null, vm.state.value.confirmation)
    }

    private fun draft() = LogDraft(
        ownerUid = "u1",
        timestampEpochMs = 1L,
        avatarId = "avatar_free_bean",
        soundId = null,
        flavor = 3,
        intensity = 50.0,
        description = "sent",
        visibility = VisibilityMode.PUBLIC,
    )

    private companion object {
        val QUESTION_WAIT = 1_600.milliseconds
        val AFTER_QUESTION_TO_FADE = 5_000.milliseconds - QUESTION_WAIT
    }

    @Test
    fun aRefusalThatBeatsTheCopyWriteStillRestoresIt() = runTest {
        val vm = viewModel()
        val events = collect(vm)

        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f1"))
        drafts.sent = "f1" to draft() // the hand-off's local write lands a moment later
        advanceTimeBy(2.seconds)
        runCurrent()

        assertEquals(listOf<MainShellEvent>(MainShellEvent.FartRejectedRestored), events)
    }

    @Test
    fun aRefusalWhileTheOsAsksKeepsTheBusyCard() = runTest {
        val vm = askableViewModel()
        val gate = CompletableDeferred<Unit>()
        notifications.requestGate = gate
        handOff(vm, id = "f1")
        vm.onAction(MainShellAction.AcceptNotificationPrompt)

        rejections.send(WriteRejected("fart.create", AppError.PermissionDenied, key = "f1"))
        runCurrent()
        assertTrue(vm.state.value.questionBusy)

        gate.complete(Unit)
        runCurrent()
        assertEquals(null, vm.state.value.confirmation)
    }

    @Test
    fun leavingTheMapTabClosesTheCardBeforeAnyQuestionIsSpent() = runTest {
        val vm = askableViewModel(SessionState.Kind.ANONYMOUS)
        vm.onAction(MainShellAction.MapTabVisible(true))
        vm.onAction(MainShellAction.LogHandedOff(logged()))

        vm.onAction(MainShellAction.MapTabVisible(false))
        advanceTimeBy(10.seconds)
        runCurrent()

        assertEquals(null, vm.state.value.confirmation)
        assertEquals(0, prompted.calls)
        assertFalse(prefs.nudgeConsumed)
    }

    @Test
    fun anOfflineFirstLogKeepsTheSignatureLineForLater() = runTest {
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val vm = viewModel()

        handOff(vm, offline = true)
        assertFalse(prefs.firstLogLineShown)

        handOff(vm)
        assertEquals(LoggedConfirmation.FIRST_LINE, vm.state.value.confirmation?.line)
    }

    @Test
    fun aUserSwitchClosesThePreviousUsersCard() = runTest {
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val vm = viewModel()
        handOff(vm)

        sessions.set(SessionState.Active("u2", SessionState.Kind.LINKED, AgeBand.ADULT))

        assertEquals(null, vm.state.value.confirmation)
    }

    @Test
    fun shareOnTheCardStopsItsCountdownUntilThePreviewCloses() = runTest {
        sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val vm = viewModel()
        handOff(vm)

        vm.onAction(MainShellAction.ShareLogged(open = true))
        advanceTimeBy(AFTER_QUESTION_TO_FADE + 5.seconds)
        runCurrent()
        assertTrue(vm.state.value.sharingLogged)
        assertTrue(vm.state.value.confirmation != null, "the card stays while the preview is open")

        vm.onAction(MainShellAction.ShareLogged(open = false))
        assertFalse(vm.state.value.sharingLogged)
        assertEquals(null, vm.state.value.confirmation)
    }

    @Test
    fun shareIsIgnoredWhileTheCardAsksItsQuestion() = runTest {
        val vm = askableViewModel()
        handOff(vm)
        assertTrue(vm.state.value.showNotificationPrompt)

        vm.onAction(MainShellAction.ShareLogged(open = true))

        assertFalse(vm.state.value.sharingLogged)
    }

    @Test
    fun shareWithoutACardDoesNothing() = runTest {
        val vm = viewModel()

        vm.onAction(MainShellAction.ShareLogged(open = true))

        assertFalse(vm.state.value.sharingLogged)
    }
}
