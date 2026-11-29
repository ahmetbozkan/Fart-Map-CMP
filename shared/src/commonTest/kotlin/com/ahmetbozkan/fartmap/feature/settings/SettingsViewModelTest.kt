package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.ANONYMOUS
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.LINKED
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsAction
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsEvent
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsViewModel
import com.ahmetbozkan.fartmap.feature.settings.presentation.SignOutPrompt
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class CountingWrites : AppWriteScope {
    var cancels = 0
    override fun launchWrite(op: String, block: suspend () -> Unit) = Unit
    override fun cancelPending() {
        cancels++
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val guest = SessionState.Active("u1", ANONYMOUS, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(guest)
    private val prefs = FakePreferencesRepository()
    private val drafts = FakeLogDraftRepository()
    private val writes = CountingWrites()
    private val marker = FakeLocalResetMarker()
    private var resets = 0
    private var resetResult: AppResult<Unit> = AppResult.Success(Unit)

    private fun newViewModel() = SettingsViewModel(
        sessions = sessions,
        preferences = prefs,
        drafts = drafts,
        signOut = SignOut(sessions, writes, {
            resets++
            resetResult
        }, prefs, marker, LocalResetLock()),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.recording(vm: SettingsViewModel): List<SettingsEvent> {
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun bothSwitchesMirrorTheStoredValues() = runTest {
        val vm = newViewModel()
        assertTrue(vm.state.value.playMarkerSounds)
        assertFalse(vm.state.value.shareTelemetry, "UNDECIDED reads as off")

        prefs.markerSounds.value = false
        prefs.consent.value = TelemetryConsent.GRANTED
        assertFalse(vm.state.value.playMarkerSounds)
        assertTrue(vm.state.value.shareTelemetry)

        prefs.consent.value = TelemetryConsent.UNAVAILABLE
        assertFalse(vm.state.value.shareTelemetry)
    }

    @Test
    fun togglingWritesTheStoreAndAnUnchangedValueWritesNothing() = runTest {
        val vm = newViewModel()

        vm.onAction(SettingsAction.SetPlayMarkerSounds(true))
        assertEquals(0, prefs.markerSoundWrites)
        vm.onAction(SettingsAction.SetPlayMarkerSounds(false))
        assertFalse(prefs.markerSounds.value)
        assertFalse(vm.state.value.playMarkerSounds)

        vm.onAction(SettingsAction.SetShareTelemetry(true))
        assertEquals(TelemetryConsent.GRANTED, prefs.consent.value)
        vm.onAction(SettingsAction.SetShareTelemetry(false))
        assertEquals(TelemetryConsent.DENIED, prefs.consent.value)
        assertFalse(vm.state.value.shareTelemetry)
    }

    @Test
    fun aFailedSwitchWriteShowsTheErrorAndTheSwitchStaysOnTheStoredValue() = runTest {
        prefs.markerSoundWriteFails = true
        prefs.consentWriteFails = true
        val vm = newViewModel()
        val events = recording(vm)

        vm.onAction(SettingsAction.SetPlayMarkerSounds(false))
        vm.onAction(SettingsAction.SetShareTelemetry(true))

        assertEquals(
            listOf<SettingsEvent>(
                SettingsEvent.ShowMessage(AppError.Unknown),
                SettingsEvent.ShowMessage(AppError.Unknown),
            ),
            events,
        )
        assertTrue(vm.state.value.playMarkerSounds)
        assertFalse(vm.state.value.shareTelemetry)
    }

    @Test
    fun binningTheDraftClearsItOnceAndSaysSo() = runTest {
        val vm = newViewModel()
        val events = recording(vm)

        vm.onAction(SettingsAction.ClearDraft)
        assertEquals(1, drafts.clears)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.DraftCleared), events)

        drafts.failWrites = true
        vm.onAction(SettingsAction.ClearDraft)
        assertEquals(SettingsEvent.ShowMessage(AppError.Unknown), events.last())
    }

    @Test
    fun aGuestGetsTheWarningAndALinkedUserTheShortConfirm() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.SignOutTapped)
        assertEquals(SignOutPrompt.GUEST, vm.state.value.signOutPrompt)

        vm.onAction(SettingsAction.CancelSignOut)
        assertNull(vm.state.value.signOutPrompt)
        assertEquals(guest, sessions.session.value)
        assertEquals(0, sessions.signOutRequests)

        sessions.set(guest.copy(kind = LINKED))
        vm.onAction(SettingsAction.SignOutTapped)
        assertEquals(SignOutPrompt.LINKED, vm.state.value.signOutPrompt)
    }

    @Test
    fun confirmingSignsOutAndWipesTheLocalData() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)

        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, sessions.signOutRequests)
        assertEquals(1, writes.cancels)
        assertEquals(1, resets)
        assertEquals(1, prefs.userScopedClears)
        assertFalse(marker.value)
        assertNull(vm.state.value.signOutPrompt)
    }

    @Test
    fun confirmWithoutAPromptDoesNothing() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.ConfirmSignOut)
        assertEquals(0, sessions.signOutRequests)
        assertFalse(vm.state.value.signingOut)
    }

    @Test
    fun blockedPeopleOpensFromSettings() = runTest {
        val vm = newViewModel()
        val events = recording(vm)

        vm.onAction(SettingsAction.OpenBlockedPeople)

        assertEquals(listOf<SettingsEvent>(SettingsEvent.OpenBlockedPeople), events)
    }

    @Test
    fun whileSigningOutEveryActionIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        sessions.signOutGate = gate
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)
        assertTrue(vm.state.value.signingOut)

        vm.onAction(SettingsAction.OpenBlockedPeople)
        assertTrue(events.isEmpty(), "Blocked people doesn't open mid sign-out")
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)
        vm.onAction(SettingsAction.ClearDraft)
        vm.onAction(SettingsAction.SetPlayMarkerSounds(false))
        assertEquals(1, sessions.signOutRequests)
        assertEquals(0, drafts.clears)
        assertEquals(0, prefs.markerSoundWrites)
        assertNull(vm.state.value.signOutPrompt)

        gate.complete(Unit)
        assertEquals(SessionState.SignedOut, sessions.session.value)
    }

    @Test
    fun aFailedSessionSignOutKeepsTheUserSignedInAndShowsTheError() = runTest {
        sessions.signOutResult = AppResult.Failure(AppError.Unknown)
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)

        assertEquals(listOf<SettingsEvent>(SettingsEvent.ShowMessage(AppError.Unknown)), events)
        assertFalse(vm.state.value.signingOut)
        assertEquals(guest, sessions.session.value)
        assertEquals(0, writes.cancels)
        assertEquals(0, resets)
        assertEquals(0, prefs.userScopedClears)
    }

    @Test
    fun aFailedWipeAfterTheSessionEndedShowsNothingAndLeavesTheMarkForTheAuthEntry() = runTest {
        // The session is gone, so the root already replaces this screen with the auth entry; the retry there finishes
        // the wipe before any sign-in. Showing the error on a screen being torn down would only flash.
        resetResult = AppResult.Failure(AppError.Unknown)
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)

        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertTrue(events.isEmpty())
        assertTrue(vm.state.value.signingOut)
        assertTrue(marker.value)
        assertEquals(1, prefs.userScopedClears)
    }

    @Test
    fun backCloses() = runTest {
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.Back)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.Close), events)
    }
}
