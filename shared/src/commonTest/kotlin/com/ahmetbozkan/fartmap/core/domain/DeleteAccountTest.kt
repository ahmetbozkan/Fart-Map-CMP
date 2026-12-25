package com.ahmetbozkan.fartmap.core.domain

import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.LocalDataReset
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeAccountDeleter
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteAccountTest {
    private val active = SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(active)
    private val deleter = FakeAccountDeleter()
    private val prefs = FakePreferencesRepository().apply { lastVisibility = VisibilityMode.PUBLIC }
    private val progress = DeletionProgress()
    private var cancels = 0
    private var resets = 0
    private val writes = object : AppWriteScope {
        override fun launchWrite(op: String, key: String?, block: suspend () -> Unit) = Unit
        override fun cancelPending() {
            cancels++
        }
    }

    private val countingReset = LocalDataReset {
        resets++
        AppResult.Success(Unit)
    }

    private fun deleteAccount() = DeleteAccount(
        deleter,
        SignOut(sessions, writes, countingReset, prefs, FakeLocalResetMarker(), LocalResetLock()),
        progress,
    )

    @Test
    fun aConfirmedDeletionSignsOutAndWipesTheDevice() = runTest {
        val result = deleteAccount()()

        assertEquals(AppResult.Success(Unit), result)
        assertEquals(1, deleter.calls)
        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, cancels)
        assertTrue(progress.takeDone())
        assertFalse(progress.takeDone(), "shown once")
        assertEquals(1, resets)
        assertNull(prefs.lastVisibility)
    }

    @Test
    fun aFailedRequestChangesNothingOnTheDevice() = runTest {
        deleter.result = AppResult.Failure(AppError.NetworkUnavailable)

        val result = deleteAccount()()

        assertEquals(AppResult.Failure(AppError.NetworkUnavailable), result)
        assertEquals(active, sessions.session.value)
        assertEquals(0, sessions.signOutRequests)
        assertEquals(DeletionProgress.Stage.STARTED, progress.stage.value)
        assertEquals(0, cancels)
        assertEquals(0, resets)
        assertEquals(VisibilityMode.PUBLIC, prefs.lastVisibility)
    }

    @Test
    fun aCallerCancelledMidRequestStillEndsSignedOutAndWiped() = runTest {
        val gate = CompletableDeferred<Unit>()
        deleter.gate = gate
        val job = launch { deleteAccount()() }
        runCurrent()

        job.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(SessionState.SignedOut, sessions.session.value)
        assertEquals(1, resets)
        assertNull(prefs.lastVisibility)
    }

    @Test
    fun aFailedSignOutAfterAGoodDeletionIsReturned() = runTest {
        sessions.signOutResult = AppResult.Failure(AppError.Unknown)

        val result = deleteAccount()()

        assertEquals(AppResult.Failure(AppError.Unknown), result)
        assertEquals(1, deleter.calls)
        assertEquals(0, resets)
    }
}
