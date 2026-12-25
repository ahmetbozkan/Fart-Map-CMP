package com.ahmetbozkan.fartmap.core.domain

import com.ahmetbozkan.fartmap.core.domain.session.AgeGateOutcome
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.LocalDataReset
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.RetryPendingLocalReset
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignInOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.domain.visibility.allowedVisibilities
import com.ahmetbozkan.fartmap.core.domain.visibility.defaultVisibility
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.DefaultsRemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class RecordingWrites : AppWriteScope {
    var cancels = 0
    override fun launchWrite(op: String, key: String?, block: suspend () -> Unit) = Unit
    override fun cancelPending() {
        cancels++
    }
}

private val OK_RESET = LocalDataReset { AppResult.Success(Unit) }
private val FAILING_RESET = LocalDataReset { AppResult.Failure(AppError.Unknown) }

private class FailingSessions : SessionRepository {
    override val session: StateFlow<SessionState> = MutableStateFlow(
        SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)
    )
    override suspend fun continueAnonymously(): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun signInWithGoogle(): AppResult<SignInOutcome> = AppResult.Success(SignInOutcome.SIGNED_IN)
    override suspend fun linkGoogle(): AppResult<LinkOutcome> = AppResult.Success(LinkOutcome.LINKED)
    override suspend fun declareBirthYear(birthYear: Int, acceptedTermsVersion: Int?): AppResult<AgeGateOutcome> =
        AppResult.Success(AgeGateOutcome.ADMITTED)
    override suspend fun signOut(): AppResult<Unit> = AppResult.Failure(AppError.NetworkUnavailable)
}

@OptIn(ExperimentalCoroutinesApi::class)
class LocalDomainTest {
    private val marker = FakeLocalResetMarker()
    private val lock = LocalResetLock()

    @Test
    fun unsetVisibilityDefaultsByAgeBand() {
        assertEquals(VisibilityMode.PUBLIC, defaultVisibility(null, AgeBand.ADULT))
        assertEquals(VisibilityMode.FOLLOWERS, defaultVisibility(null, AgeBand.TEEN))
        assertEquals(VisibilityMode.FOLLOWERS, defaultVisibility(null, AgeBand.UNKNOWN))
    }

    @Test
    fun lastUsedVisibilityWinsButNeverPreselectsPublicForMinorsOrUnknown() {
        AgeBand.entries.forEach { band ->
            assertEquals(VisibilityMode.PRIVATE, defaultVisibility(VisibilityMode.PRIVATE, band))
            assertEquals(VisibilityMode.FOLLOWERS, defaultVisibility(VisibilityMode.FOLLOWERS, band))
        }
        assertEquals(VisibilityMode.PUBLIC, defaultVisibility(VisibilityMode.PUBLIC, AgeBand.ADULT))
        assertEquals(VisibilityMode.FOLLOWERS, defaultVisibility(VisibilityMode.PUBLIC, AgeBand.TEEN))
        assertEquals(VisibilityMode.FOLLOWERS, defaultVisibility(VisibilityMode.PUBLIC, AgeBand.UNKNOWN))
    }

    @Test
    fun publicIsOfferedToAdultsOnly() {
        assertEquals(VisibilityMode.entries.toList(), allowedVisibilities(AgeBand.ADULT))
        assertEquals(listOf(VisibilityMode.FOLLOWERS, VisibilityMode.PRIVATE), allowedVisibilities(AgeBand.TEEN))
        assertEquals(listOf(VisibilityMode.FOLLOWERS, VisibilityMode.PRIVATE), allowedVisibilities(AgeBand.UNKNOWN))
    }

    @Test
    fun unknownVisibilityDecodesToPrivate() {
        assertEquals(VisibilityMode.PRIVATE, VisibilityMode.fromWire("EVERYONE"))
        assertEquals(VisibilityMode.PRIVATE, VisibilityMode.fromWire(null))
        VisibilityMode.entries.forEach { assertEquals(it, VisibilityMode.fromWire(it.wireName)) }
    }

    @Test
    fun signOutEndsSessionCancelsWritesResetsAndClearsUserKeys() = runTest {
        val sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
        val writes = RecordingWrites()
        val prefs = FakePreferencesRepository().apply {
            firstOpenDone = true
            lastVisibility = VisibilityMode.PUBLIC
        }
        var resets = 0
        val reset = LocalDataReset {
            resets++
            AppResult.Success(Unit)
        }

        val result = SignOut(sessions, writes, reset, prefs, marker, lock)()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, writes.cancels)
        assertEquals(1, resets)
        assertNull(prefs.lastVisibility)
        assertTrue(prefs.firstOpenDone) // device-scoped, survives sign-out
    }

    @Test
    fun failedSessionSignOutWipesNothing() = runTest {
        val writes = RecordingWrites()
        val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        var resets = 0
        val reset = LocalDataReset {
            resets++
            AppResult.Success(Unit)
        }

        val result = SignOut(FailingSessions(), writes, reset, prefs, marker, lock)()

        assertEquals(AppResult.Failure(AppError.NetworkUnavailable), result)
        assertEquals(0, writes.cancels)
        assertEquals(0, resets)
        assertEquals(VisibilityMode.PUBLIC, prefs.lastVisibility)
    }

    @Test
    fun userKeysAreClearedEvenWhenTheCacheWipeFailsOrThrows() = runTest {
        val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        val failed = SignOut(InMemorySessionRepository(), RecordingWrites(), FAILING_RESET, prefs, marker, lock)()
        assertEquals(AppResult.Failure(AppError.Unknown), failed)
        assertNull(prefs.lastVisibility)

        val prefs2 = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        val throwing = LocalDataReset { error("SDK blew up") }
        runCatching { SignOut(InMemorySessionRepository(), RecordingWrites(), throwing, prefs2, marker, lock)() }
        assertEquals(1, prefs2.userScopedClears)
        assertNull(prefs2.lastVisibility)
    }

    @Test
    fun theWipeIsMarkedPendingBeforeTheSessionEndsAndClearedOnlyAfterItSucceeds() = runTest {
        val prefs = FakePreferencesRepository()
        val sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        var pendingDuringReset: Boolean? = null
        val ok = SignOut(sessions, RecordingWrites(), {
            pendingDuringReset = marker.value
            AppResult.Success(Unit)
        }, prefs, marker, lock)()
        assertEquals(AppResult.Success(Unit), ok)
        assertEquals(true, pendingDuringReset)
        assertFalse(marker.value)

        val failedMarker = FakeLocalResetMarker()
        SignOut(InMemorySessionRepository(), RecordingWrites(), FAILING_RESET, prefs, failedMarker, lock)()
        assertTrue(failedMarker.value)

        val throwingMarker = FakeLocalResetMarker()
        runCatching {
            SignOut(InMemorySessionRepository(), RecordingWrites(), { error("boom") }, prefs, throwingMarker, lock)()
        }
        assertTrue(throwingMarker.value)
    }

    @Test
    fun aMarkThatCantBeStoredStopsTheSignOut() = runTest {
        val prefs = FakePreferencesRepository()
        marker.setFails = true
        val sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
        val writes = RecordingWrites()
        var resets = 0
        val result = SignOut(sessions, writes, {
            resets++
            AppResult.Success(Unit)
        }, prefs, marker, lock)()
        assertEquals(AppResult.Failure(AppError.Unknown), result)
        assertTrue(sessions.session.value is SessionState.Active)
        assertEquals(0, writes.cancels)
        assertEquals(0, resets)
        assertEquals(0, prefs.userScopedClears)
    }

    @Test
    fun aFailedMarkClearAfterAGoodWipeDoesntFailTheSignOutButFailsTheRetry() = runTest {
        val prefs = FakePreferencesRepository()
        marker.clearFails = true
        val result = SignOut(InMemorySessionRepository(), RecordingWrites(), OK_RESET, prefs, marker, lock)()
        assertEquals(AppResult.Success(Unit), result)
        assertTrue(marker.value)

        val retried = RetryPendingLocalReset(marker, lock, prefs) { AppResult.Success(Unit) }()
        assertEquals(AppResult.Failure(AppError.Unknown), retried)
    }

    @Test
    fun aCallerCancelledDuringTheSessionSignOutStillGetsAFullWipe() = runTest {
        val gate = CompletableDeferred<Unit>()
        val sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT))
            .apply { signOutGate = gate }
        val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        val writes = RecordingWrites()
        var resets = 0
        val job = launch {
            SignOut(sessions, writes, {
                resets++
                AppResult.Success(Unit)
            }, prefs, marker, lock)()
        }
        runCurrent()
        job.cancel()
        gate.complete(Unit)
        job.join()
        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, writes.cancels)
        assertEquals(1, resets)
        assertNull(prefs.lastVisibility)
        assertFalse(marker.value)
    }

    @Test
    fun aCallerCancelledDuringTheResetStillClearsTheUserKeys() = runTest {
        val gate = CompletableDeferred<Unit>()
        val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        val job = launch {
            SignOut(InMemorySessionRepository(), RecordingWrites(), {
                gate.await()
                AppResult.Success(Unit)
            }, prefs, marker, lock)()
        }
        runCurrent()
        assertTrue(marker.value) // a process killed here leaves the mark for the auth entry
        job.cancel()
        gate.complete(Unit)
        job.join()
        assertNull(prefs.lastVisibility)
        assertFalse(marker.value)
    }

    @Test
    fun aRetryDuringASignOutWipeWaitsForItAndDoesntWipeAgain() = runTest {
        val gate = CompletableDeferred<Unit>()
        var resets = 0
        var concurrent = 0
        var maxConcurrent = 0
        val reset = LocalDataReset {
            resets++
            concurrent++
            maxConcurrent = maxOf(maxConcurrent, concurrent)
            gate.await()
            concurrent--
            AppResult.Success(Unit)
        }
        val prefs = FakePreferencesRepository()
        val signOut = launch {
            SignOut(InMemorySessionRepository(), RecordingWrites(), reset, prefs, marker, lock)()
        }
        runCurrent()
        assertTrue(marker.value) // the auth entry is already showing, the wipe is still running

        val retry = async { RetryPendingLocalReset(marker, lock, prefs, reset)() }
        runCurrent()
        assertEquals(1, resets, "the retry waits instead of starting a second wipe")

        gate.complete(Unit)
        signOut.join()
        assertEquals(AppResult.Success(Unit), retry.await())
        assertEquals(1, resets, "the finished wipe isn't redone")
        assertEquals(1, maxConcurrent)
        assertFalse(marker.value)
    }

    @Test
    fun retryResetsOnlyWhenPendingAndKeepsTheMarkOnFailure() = runTest {
        var resets = 0
        var next: AppResult<Unit> = AppResult.Success(Unit)
        val prefs = FakePreferencesRepository()
        val retry = RetryPendingLocalReset(marker, lock, prefs) {
            resets++
            next
        }
        assertEquals(AppResult.Success(Unit), retry())
        assertEquals(0, resets)
        assertEquals(0, prefs.userScopedClears)

        marker.value = true
        next = AppResult.Failure(AppError.Unknown)
        assertEquals(AppResult.Failure(AppError.Unknown), retry())
        assertTrue(marker.value)
        assertEquals(1, prefs.userScopedClears, "the keys are cleared even when the wipe fails")

        next = AppResult.Success(Unit)
        prefs.lastVisibility = VisibilityMode.PUBLIC
        assertEquals(AppResult.Success(Unit), retry())
        assertEquals(2, resets)
        assertNull(prefs.lastVisibility, "the retry also clears the old account's keys")
        assertFalse(marker.value)
    }

    @Test
    fun aRetryCancelledMidWipeStillFinishesTheCleanup() = runTest {
        val gate = CompletableDeferred<Unit>()
        val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
        marker.value = true
        val job = launch {
            RetryPendingLocalReset(marker, lock, prefs) {
                gate.await()
                AppResult.Success(Unit)
            }()
        }
        runCurrent()
        job.cancel()
        gate.complete(Unit)
        job.join()
        assertNull(prefs.lastVisibility)
        assertFalse(marker.value)
    }

    @Test
    fun clearFailureIsReportedAndKeepsTheMarkUntilTheRetryClearsTheKeys() = runTest {
        val prefs = FakePreferencesRepository().apply {
            clearError = AppError.Unknown
            lastVisibility = VisibilityMode.PUBLIC
        }
        val result = SignOut(InMemorySessionRepository(), RecordingWrites(), OK_RESET, prefs, marker, lock)()
        assertEquals(AppResult.Failure(AppError.Unknown), result)
        assertTrue(marker.value, "a wiped cache with uncleared keys is still pending")

        val retry = RetryPendingLocalReset(marker, lock, prefs, OK_RESET)
        assertEquals(AppResult.Failure(AppError.Unknown), retry())
        assertTrue(marker.value)

        prefs.clearError = null
        assertEquals(AppResult.Success(Unit), retry())
        assertNull(prefs.lastVisibility)
        assertFalse(marker.value)
    }

    @Test
    fun remoteConfigServesSafeDefaults() {
        val config = DefaultsRemoteConfig()
        assertEquals(3L, config.get(RemoteConfigKeys.RewardedAdDailyCap))
        assertTrue(config.get(RemoteConfigKeys.StarterPackOfferEnabled))
        assertEquals("default", config.get(RemoteConfigKeys.OfferingId))
        assertEquals(RemoteConfigKeys.all.size, RemoteConfigKeys.all.map { it.name }.toSet().size)
    }
}
