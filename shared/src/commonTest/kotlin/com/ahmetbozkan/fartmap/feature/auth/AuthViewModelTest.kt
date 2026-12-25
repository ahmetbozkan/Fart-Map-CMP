package com.ahmetbozkan.fartmap.feature.auth

import com.ahmetbozkan.fartmap.core.domain.session.AgeGateOutcome
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.RetryPendingLocalReset
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignInOutcome
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthAction
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthEvent
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthMethod
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthState
import com.ahmetbozkan.fartmap.feature.auth.presentation.AuthViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

private class FakeSessionRepository : SessionRepository {
    val state = MutableStateFlow<SessionState>(SessionState.SignedOut)
    var nextError: AppError? = null
    var googleOutcome = SignInOutcome.SIGNED_IN
    var googleCalls = 0
    var anonymousCalls = 0

    /** When set, Google sign-in suspends until it completes (to observe the in-progress state). */
    var googleGate: CompletableDeferred<Unit>? = null
    override val session: StateFlow<SessionState> = state

    override suspend fun continueAnonymously(): AppResult<Unit> {
        anonymousCalls++
        nextError?.let { return AppResult.Failure(it) }
        state.value = SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
        return AppResult.Success(Unit)
    }

    override suspend fun signInWithGoogle(): AppResult<SignInOutcome> {
        googleCalls++
        googleGate?.await()
        nextError?.let { return AppResult.Failure(it) }
        if (googleOutcome == SignInOutcome.SIGNED_IN) state.value = SessionState.NeedsAgeBand(SessionState.Kind.LINKED)
        return AppResult.Success(googleOutcome)
    }

    override suspend fun linkGoogle(): AppResult<LinkOutcome> = AppResult.Success(LinkOutcome.LINKED)

    override suspend fun declareBirthYear(birthYear: Int, acceptedTermsVersion: Int?): AppResult<AgeGateOutcome> =
        AppResult.Success(AgeGateOutcome.ADMITTED)

    override suspend fun signOut(): AppResult<Unit> {
        state.value = SessionState.SignedOut
        return AppResult.Success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {
    private val sessions = FakeSessionRepository()
    private val marker = FakeLocalResetMarker()
    private val deletion = DeletionProgress()
    private val network = FakeNetworkStatus()
    private var resets = 0
    private var resetResult: AppResult<Unit> = AppResult.Success(Unit)

    private fun newViewModel() = AuthViewModel(
        sessions,
        RetryPendingLocalReset(marker, LocalResetLock(), FakePreferencesRepository()) {
            resets++
            resetResult
        },
        deletion,
        network,
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test
    fun aDeletedAccountIsMentionedOnceAlsoByAScreenOlderThanTheDeletion() = runTest {
        val old = newViewModel()
        val events = mutableListOf<AuthEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { old.events.collect { events += it } }
        assertTrue(events.isEmpty())

        deletion.finish()
        assertEquals(listOf<AuthEvent>(AuthEvent.AccountDeleted), events)

        val next = newViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { next.events.collect { events += it } }
        assertEquals(1, events.size)
    }

    @Test
    fun aScreenOpenedAfterTheDeletionMentionsIt() = runTest {
        deletion.finish()
        assertEquals(AuthEvent.AccountDeleted, newViewModel().events.first())
    }

    @Test
    fun withNoPendingWipeSignInGoesStraightThrough() = runTest {
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(0, resets)
        assertEquals(1, sessions.anonymousCalls)
    }

    @Test
    fun aPendingWipeIsFinishedBeforeEitherSignIn() = runTest {
        marker.value = true
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(1, resets)
        assertFalse(marker.value)
        assertEquals(1, sessions.googleCalls)

        marker.value = true
        sessions.state.value = SessionState.SignedOut
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(2, resets)
        assertEquals(1, sessions.anonymousCalls)
    }

    @Test
    fun aFailedPendingWipeStartsNoSessionAndShowsTheError() = runTest {
        marker.value = true
        resetResult = AppResult.Failure(AppError.Unknown)
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(AppError.Unknown, vm.state.value.problem)
        assertEquals(0, sessions.anonymousCalls)
        assertEquals(SessionState.SignedOut, sessions.state.value)
        assertTrue(marker.value)
        assertFalse(vm.state.value.isWorking)

        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(0, sessions.googleCalls)
    }

    @Test
    fun continueWithoutAccountStartsAnAnonymousSession() = runTest {
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT), sessions.state.value)
        assertFalse(vm.state.value.isWorking)
    }

    @Test
    fun aFailureStaysOnThePageAndSignedOut() = runTest {
        sessions.nextError = AppError.NetworkUnavailable
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(AppError.NetworkUnavailable, vm.state.value.problem)
        assertEquals(SessionState.SignedOut, sessions.state.value)
        assertFalse(vm.state.value.isWorking)
    }

    @Test
    fun googleSignInHandsOverToTheSessionAndClearsProgress() = runTest {
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(1, sessions.googleCalls)
        assertEquals(SessionState.NeedsAgeBand(SessionState.Kind.LINKED), sessions.state.value)
        assertNull(vm.state.value.inProgress)
    }

    @Test
    fun googleShowsItsProgressAndIgnoresEveryTapUntilDone() = runTest {
        val gate = CompletableDeferred<Unit>()
        sessions.googleGate = gate
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(AuthMethod.GOOGLE, vm.state.value.inProgress)
        assertTrue(vm.state.value.isEnabled(AuthMethod.GOOGLE))
        assertFalse(vm.state.value.isEnabled(AuthMethod.GUEST))

        vm.onAction(AuthAction.ContinueWithGoogle)
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(1, sessions.googleCalls)
        assertEquals(0, sessions.anonymousCalls)

        gate.complete(Unit)
        assertNull(vm.state.value.inProgress)
    }

    @Test
    fun aFailureWhileOfflineSaysOfflineEvenWhenTheProviderCannotTell() = runTest {
        sessions.nextError = AppError.Unknown
        network.online = false
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(AppError.NetworkUnavailable, vm.state.value.problem)
    }

    @Test
    fun aFailedLocalWipeIsNotBlamedOnTheConnection() = runTest {
        marker.value = true
        resetResult = AppResult.Failure(AppError.Unknown)
        network.online = false
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(AppError.Unknown, vm.state.value.problem)
    }

    @Test
    fun theProblemGoesAwayAsSoonAsTheNextTryStarts() = runTest {
        sessions.nextError = AppError.NetworkUnavailable
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithoutAccount)
        assertEquals(AppError.NetworkUnavailable, vm.state.value.problem)

        sessions.googleGate = CompletableDeferred()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertNull(vm.state.value.problem)
        assertTrue(vm.state.value.isWorking)
    }

    @Test
    fun cancellingGoogleAfterAFailureLeavesNoProblemBehind() = runTest {
        sessions.nextError = AppError.Unknown
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        sessions.nextError = null
        sessions.googleOutcome = SignInOutcome.CANCELLED
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(AuthState(), vm.state.value)
    }

    @Test
    fun cancellingGoogleIsSilentAndReenablesTheButtons() = runTest {
        sessions.googleOutcome = SignInOutcome.CANCELLED
        val vm = newViewModel()
        val events = mutableListOf<AuthEvent>()
        val collecting = UnconfinedTestDispatcher(testScheduler)
        backgroundScope.launch(collecting) { vm.events.collect { events += it } }
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(emptyList(), events)
        assertEquals(SessionState.SignedOut, sessions.state.value)
        assertFalse(vm.state.value.isWorking)
    }

    @Test
    fun aGoogleFailureStaysOnThePageAndCanBeRetried() = runTest {
        sessions.nextError = AppError.Unknown
        val vm = newViewModel()
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertEquals(AppError.Unknown, vm.state.value.problem)
        assertFalse(vm.state.value.isWorking)

        sessions.nextError = null
        vm.onAction(AuthAction.ContinueWithGoogle)
        assertNull(vm.state.value.problem)
        assertEquals(2, sessions.googleCalls)
        assertEquals(SessionState.NeedsAgeBand(SessionState.Kind.LINKED), sessions.state.value)
    }
}
