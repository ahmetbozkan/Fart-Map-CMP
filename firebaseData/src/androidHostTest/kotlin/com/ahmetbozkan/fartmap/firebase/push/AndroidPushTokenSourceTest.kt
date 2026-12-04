package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val TOKEN = "secret-fcm-token"

private class FakeMessagingClient : MessagingClient {
    val calls = mutableListOf<String>()
    var token = TOKEN
    var failure: Exception? = null
    var gate: CompletableDeferred<Unit>? = null

    override var isAutoInitEnabled = false
        set(value) {
            field = value
            calls += "autoInit=$value"
        }

    override suspend fun getToken(): String {
        run("get")
        return token
    }

    override suspend fun deleteToken() = run("delete")

    private suspend fun run(call: String) {
        calls += call
        gate?.await()
        failure?.let { throw it }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AndroidPushTokenSourceTest {
    private val client = FakeMessagingClient()
    private val logs = mutableListOf<LogRecord>()
    private val source = AndroidPushTokenSource(client, Logger(listOf(LogSink { logs += it })))

    private fun events() = logs.map { it.eventName }

    @Test
    fun tokenTurnsAutoInitOnBeforeFetching() = runTest {
        assertEquals(TOKEN, source.token())
        assertEquals(listOf("autoInit=true", "get"), client.calls)
    }

    @Test
    fun aBlankTokenIsNoToken() = runTest {
        client.token = " "

        assertNull(source.token())
    }

    @Test
    fun aHangingFetchIsGivenUpAfterTheTimeout() = runTest {
        client.gate = CompletableDeferred()

        assertNull(source.token())

        assertEquals(AndroidPushTokenSource.TOKEN_TIMEOUT_MS, currentTime)
        assertEquals(listOf("push_token_timeout"), events())
    }

    @Test
    fun aFailedFetchIsLoggedWithoutTheToken() = runTest {
        client.failure = IllegalStateException("no play services for $TOKEN")

        assertNull(source.token())

        assertEquals(listOf("push_token_failed"), events())
        assertFalse(TOKEN in logs.joinToString())
    }

    @Test
    fun deleteTurnsAutoInitOffBeforeDeleting() = runTest {
        assertTrue(source.deleteToken())
        assertEquals(listOf("autoInit=false", "delete"), client.calls)
    }

    @Test
    fun aFailedDeleteIsFalse() = runTest {
        client.failure = IllegalStateException("offline")

        assertFalse(source.deleteToken())
        assertEquals(listOf("push_token_failed"), events())
    }

    @Test
    fun aHangingDeleteIsFalse() = runTest {
        client.gate = CompletableDeferred()

        assertFalse(source.deleteToken())
        assertEquals(listOf("push_token_timeout"), events())
    }

    @Test
    fun aNewTokenEmitsOneChange() = runTest {
        val seen = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { source.tokenChanges.toList(seen) }

        source.onNewToken()

        assertEquals(1, seen.size)
        assertTrue(logs.isEmpty())
    }
}
