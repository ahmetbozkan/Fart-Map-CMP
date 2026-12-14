package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.ANONYMOUS
import com.ahmetbozkan.fartmap.core.domain.session.SessionState.Kind.LINKED
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeAccountDeleter
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePushDeviceRegistration
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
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
    override fun launchWrite(op: String, key: String?, block: suspend () -> Unit) = Unit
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

    private val deleter = FakeAccountDeleter()
    private val pushDevices = FakePushDeviceRegistration()

    private fun newViewModel(environment: AppEnvironment = AppEnvironment.PROD): SettingsViewModel {
        val signOut = SignOut(sessions, writes, {
            resets++
            resetResult
        }, prefs, marker, LocalResetLock())
        return SettingsViewModel(
            sessions = sessions,
            preferences = prefs,
            drafts = drafts,
            signOut = signOut,
            deleteAccount = DeleteAccount(deleter, signOut),
            pushDevices = pushDevices,
            environment = environment,
        )
    }

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.recording(vm: SettingsViewModel): List<SettingsEvent> {
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun thePushDeviceIsUnregisteredBeforeTheSessionEnds() = runTest {
        var signOutsAtUnregister = -1
        pushDevices.onUnregister = { signOutsAtUnregister = sessions.signOutRequests }
        val vm = newViewModel()
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ConfirmSignOut)

        assertEquals(1, pushDevices.unregisters)
        assertEquals(0, signOutsAtUnregister)
        assertEquals(1, sessions.signOutRequests)
    }

    @Test
    fun deletingTheAccountLeavesTheDevicesToTheServer() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)

        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(0, pushDevices.unregisters)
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
    fun componentGalleryOpensOnlyInDevBuilds() = runTest {
        val prod = newViewModel(AppEnvironment.PROD)
        val prodEvents = recording(prod)
        assertFalse(prod.state.value.showComponentGallery)
        prod.onAction(SettingsAction.OpenComponentGallery)
        assertTrue(prodEvents.isEmpty(), "Prod builds never open the gallery")

        val dev = newViewModel(AppEnvironment.DEV)
        val devEvents = recording(dev)
        assertTrue(dev.state.value.showComponentGallery)
        dev.onAction(SettingsAction.OpenComponentGallery)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.OpenComponentGallery), devEvents)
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
    fun deleteAccountAsksFirstForGuestsAndLinkedUsersAndCancelDoesNothing() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.DeleteAccountTapped)
        assertTrue(vm.state.value.deletePrompt)

        vm.onAction(SettingsAction.CancelDeleteAccount)
        assertFalse(vm.state.value.deletePrompt)
        assertEquals(0, deleter.calls)
        assertEquals(guest, sessions.session.value)

        sessions.set(guest.copy(kind = LINKED))
        vm.onAction(SettingsAction.DeleteAccountTapped)
        assertTrue(vm.state.value.deletePrompt)

        sessions.set(SessionState.SignedOut)
        vm.onAction(SettingsAction.CancelDeleteAccount)
        vm.onAction(SettingsAction.DeleteAccountTapped)
        assertFalse(vm.state.value.deletePrompt, "no prompt without an Active session")
    }

    @Test
    fun confirmDeleteWithoutAPromptDoesNothing() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.ConfirmDeleteAccount)
        assertEquals(0, deleter.calls)
        assertFalse(vm.state.value.deletingAccount)
    }

    @Test
    fun confirmingDeletesOnceThenSignsOutAndWipes() = runTest {
        val vm = newViewModel()
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)

        assertEquals(1, deleter.calls)
        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, resets)
        assertEquals(1, prefs.userScopedClears)
        assertFalse(vm.state.value.deletePrompt)
    }

    @Test
    fun whileDeletingEveryActionIsIgnored() = runTest {
        val gate = CompletableDeferred<Unit>()
        deleter.gate = gate
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)
        assertTrue(vm.state.value.deletingAccount)
        assertTrue(vm.state.value.busy)

        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)
        vm.onAction(SettingsAction.SignOutTapped)
        vm.onAction(SettingsAction.ClearDraft)
        vm.onAction(SettingsAction.OpenBlockedPeople)
        assertEquals(1, deleter.calls)
        assertNull(vm.state.value.signOutPrompt)
        assertFalse(vm.state.value.deletePrompt)
        assertEquals(0, drafts.clears)
        assertTrue(events.isEmpty())

        gate.complete(Unit)
        assertEquals(SessionState.SignedOut, sessions.session.value)
    }

    @Test
    fun aFailedDeletionKeepsTheUserSignedInAndShowsTheError() = runTest {
        deleter.result = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)

        assertEquals(listOf<SettingsEvent>(SettingsEvent.ShowMessage(AppError.NetworkUnavailable)), events)
        assertFalse(vm.state.value.deletingAccount)
        assertEquals(guest, sessions.session.value)
        assertEquals(0, resets)
        assertEquals(0, prefs.userScopedClears)
    }

    @Test
    fun aFailedSignOutAfterTheServerDeletedIsShownAndATapAgainFinishesIt() = runTest {
        // The server already deleted; the ID token stays valid for a while, so the retried call is an idempotent
        // no-op on the server (Auth user already gone counts as done) and the local sign-out runs again.
        sessions.signOutResult = AppResult.Failure(AppError.Unknown)
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)

        assertEquals(listOf<SettingsEvent>(SettingsEvent.ShowMessage(AppError.Unknown)), events)
        assertFalse(vm.state.value.deletingAccount)
        assertEquals(guest, sessions.session.value)

        sessions.signOutResult = AppResult.Success(Unit)
        vm.onAction(SettingsAction.DeleteAccountTapped)
        vm.onAction(SettingsAction.ConfirmDeleteAccount)

        assertEquals(2, deleter.calls)
        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, resets)
    }

    @Test
    fun backCloses() = runTest {
        val vm = newViewModel()
        val events = recording(vm)
        vm.onAction(SettingsAction.Back)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.Close), events)
    }
}
