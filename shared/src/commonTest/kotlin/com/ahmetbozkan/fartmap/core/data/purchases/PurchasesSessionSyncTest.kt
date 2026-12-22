package com.ahmetbozkan.fartmap.core.data.purchases

import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakePurchasesClient
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class PurchasesSessionSyncTest {
    private val sessions = InMemorySessionRepository(SessionState.Loading)
    private val client = FakePurchasesClient()

    private fun TestScope.started() {
        PurchasesSessionSync(sessions, client, Logger(emptyList()))
            .start(CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)))
    }

    private fun active(uid: String, kind: SessionState.Kind) = SessionState.Active(uid, kind, AgeBand.ADULT)

    @Test
    fun guestsAreSignedInOnceAndLinkingKeepsTheUser() = runTest {
        started()
        assertEquals(emptyList(), client.calls)

        sessions.set(active("u1", SessionState.Kind.ANONYMOUS))
        sessions.set(active("u1", SessionState.Kind.LINKED))
        assertEquals(listOf("signIn u1"), client.calls)
    }

    @Test
    fun aFailedSignInDoesNotStopLaterSwitches() = runTest {
        started()
        client.signInError = AppError.NetworkUnavailable
        sessions.set(active("u1", SessionState.Kind.ANONYMOUS))
        sessions.set(SessionState.SignedOut)
        sessions.set(active("u2", SessionState.Kind.LINKED))
        assertEquals(listOf("signIn u1", "signOut", "signIn u2"), client.calls)
    }
}
