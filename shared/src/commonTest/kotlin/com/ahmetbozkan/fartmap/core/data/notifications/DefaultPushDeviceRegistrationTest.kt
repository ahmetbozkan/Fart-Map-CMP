package com.ahmetbozkan.fartmap.core.data.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeDeviceTokenRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.fakes.FakePushDeviceIdStore
import com.ahmetbozkan.fartmap.core.fakes.FakePushTokenSource
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.fakes.Registration
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultPushDeviceRegistrationTest {
    private val active = SessionState.Active("alice-uid", SessionState.Kind.LINKED, AgeBand.ADULT)
    private val sessions = InMemorySessionRepository(active)
    private val permission = FakeNotificationPermissionProvider()
    private val tokens = FakePushTokenSource()
    private val devices = FakeDeviceTokenRepository()
    private val ids = FakePushDeviceIdStore()
    private val logs = mutableListOf<LogRecord>()

    private val registration = DefaultPushDeviceRegistration(
        session = sessions,
        permission = permission,
        tokens = tokens,
        devices = devices,
        deviceIds = ids,
        logger = Logger(listOf(LogSink { logs += it })),
    )

    private fun TestScope.start() = registration.start(
        CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    )

    private fun written(token: String = "token-1", uid: String = "alice-uid", id: String = "device-1") =
        Registration(uid, id, token, DevicePlatform.ANDROID)

    private fun logged(event: String) = logs.any { it.eventName == event }

    @Test
    fun anActivePermittedSessionRegistersOnce() = runTest {
        start()

        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun repeatTriggersWriteNothingUntilTheTokenChanges() = runTest {
        start()
        registration.sync()
        sessions.set(active.copy(kind = SessionState.Kind.ANONYMOUS))
        assertEquals(1, devices.registered.size)

        tokens.token = "token-2"
        registration.sync()

        assertEquals(listOf(written(), written("token-2")), devices.registered)
    }

    @Test
    fun aTokenChangeRewritesTheDoc() = runTest {
        start()

        tokens.token = "token-2"
        tokens.emitChange()

        assertEquals(listOf(written(), written("token-2")), devices.registered)
    }

    @Test
    fun losingThePermissionRemovesTheDocOnce() = runTest {
        ids.id = "stored"
        permission.status = NotificationPermission.BLOCKED
        start()
        permission.status = NotificationPermission.ASKABLE
        registration.sync()

        assertEquals(listOf("alice-uid" to "stored"), devices.removed)
        assertTrue(devices.registered.isEmpty())
    }

    @Test
    fun withoutAStoredIdNothingIsRemovedOrCreated() = runTest {
        permission.status = NotificationPermission.ASKABLE
        start()

        assertTrue(devices.removed.isEmpty())
        assertEquals(0, ids.created)
    }

    @Test
    fun aLaterGrantRegisters() = runTest {
        permission.status = NotificationPermission.ASKABLE
        start()

        permission.status = NotificationPermission.GRANTED
        registration.sync()

        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun unregisterRemovesTheDocAndTokenAndStopsWritesForThatUser() = runTest {
        start()

        registration.unregister()
        registration.sync()
        tokens.token = "token-2"
        tokens.emitChange()

        assertEquals(listOf("alice-uid" to "device-1"), devices.removedAndWaited)
        assertEquals(1, tokens.deleteCalls)
        assertEquals(1, devices.registered.size)

        sessions.set(SessionState.SignedOut)
        ids.id = null // user-scoped: the sign-out wipes it
        sessions.set(active.copy(uid = "bob-uid"))

        assertEquals(written("token-2", "bob-uid", "device-2"), devices.registered.last())
    }

    @Test
    fun aHangingRemovalIsGivenUpAfterTheTimeout() = runTest {
        start()
        devices.removeGate = CompletableDeferred()
        val before = currentTime

        registration.unregister()

        assertEquals(DefaultPushDeviceRegistration.UNREGISTER_TIMEOUT_MS, currentTime - before)
        assertEquals(1, tokens.deleteCalls)
        assertTrue(logged("push_unregister_timeout"))
    }

    @Test
    fun theSameUserSigningBackInRegistersAgain() = runTest {
        start()
        registration.unregister()

        sessions.set(SessionState.SignedOut)
        ids.id = null
        sessions.set(active)

        assertEquals(listOf(written(), written(id = "device-2")), devices.registered)
    }

    @Test
    fun aSessionEndingWithoutUnregisterForgetsTheLastWrite() = runTest {
        start()

        sessions.set(SessionState.SignedOut)
        ids.id = null
        sessions.set(active)

        assertEquals(listOf(written(), written(id = "device-2")), devices.registered)
    }

    @Test
    fun aStalledTokenFetchNeitherDelaysUnregisterNorWritesAfterIt() = runTest {
        val gate = CompletableDeferred<Unit>()
        tokens.tokenGate = gate
        ids.id = "stored"
        start()
        val before = currentTime

        registration.unregister()
        gate.complete(Unit)

        assertEquals(0, currentTime - before)
        assertEquals(listOf("alice-uid" to "stored"), devices.removedAndWaited)
        assertTrue(devices.registered.isEmpty())
    }

    @Test
    fun aFailedIdReadKeepsTheRemovalForTheNextTrigger() = runTest {
        ids.id = "stored"
        ids.failCurrent = true
        permission.status = NotificationPermission.BLOCKED
        start()
        assertTrue(devices.removed.isEmpty())

        ids.failCurrent = false
        registration.sync()

        assertEquals(listOf("alice-uid" to "stored"), devices.removed)
    }

    @Test
    fun anUnsupportedSourceTouchesNothing() = runTest {
        tokens.isSupported = false
        ids.id = "stored"
        start()
        registration.sync()
        registration.unregister()

        assertTrue(devices.registered.isEmpty())
        assertTrue(devices.removed.isEmpty())
        assertTrue(devices.removedAndWaited.isEmpty())
        assertEquals(0, tokens.deleteCalls)
        assertEquals(0, ids.created)
    }

    @Test
    fun nothingIsWrittenWithoutAnActiveSession() = runTest {
        sessions.set(SessionState.SignedOut)
        start()
        registration.sync()
        sessions.set(SessionState.NeedsAgeBand(SessionState.Kind.LINKED))
        registration.sync()

        assertTrue(devices.registered.isEmpty())
        assertEquals(0, ids.created)
    }

    @Test
    fun aMissingTokenIsLoggedAndRetriedOnTheNextTrigger() = runTest {
        tokens.token = null
        start()
        assertTrue(devices.registered.isEmpty())
        assertTrue(logged("push_token_unavailable"))

        tokens.token = "token-1"
        registration.sync()

        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun aFailedDeviceIdIsRetriedOnTheNextTrigger() = runTest {
        ids.failCreate = true
        start()
        assertTrue(devices.registered.isEmpty())

        ids.failCreate = false
        registration.sync()

        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun aSessionEndingWithoutUnregisterRotatesTheToken() = runTest {
        start()

        sessions.set(SessionState.SignedOut)

        assertEquals(1, tokens.deleteCalls)
        assertEquals(listOf(true, false), ids.rotationWrites)
        assertFalse(ids.rotationPending)
    }

    @Test
    fun aConfirmedUnregisterNeedsNoRotation() = runTest {
        start()

        registration.unregister()
        sessions.set(SessionState.SignedOut)

        assertEquals(1, tokens.deleteCalls)
        assertTrue(ids.rotationWrites.isEmpty())
    }

    @Test
    fun aFailedUnregisterDeleteLeavesTheRotationPending() = runTest {
        tokens.deleteResult = false
        start()

        registration.unregister()
        sessions.set(SessionState.SignedOut)

        assertEquals(2, tokens.deleteCalls)
        assertTrue(ids.rotationPending)
    }

    @Test
    fun aTimedOutUnregisterDeleteIsRotatedAtSessionEnd() = runTest {
        val gate = CompletableDeferred<Unit>()
        tokens.deleteGate = gate
        start()

        registration.unregister()
        sessions.set(SessionState.SignedOut)
        assertTrue(ids.rotationPending)
        gate.complete(Unit)
        testScheduler.runCurrent()

        assertEquals(2, tokens.deleteCalls)
        assertFalse(ids.rotationPending)
    }

    @Test
    fun aStoredMarkIsRotatedEvenSignedOut() = runTest {
        ids.rotationPending = true
        sessions.set(SessionState.SignedOut)
        start()

        registration.sync()

        assertEquals(1, tokens.deleteCalls)
        assertFalse(ids.rotationPending)
    }

    @Test
    fun nothingIsRegisteredWhileTheRotationFails() = runTest {
        ids.rotationPending = true
        tokens.deleteResult = false
        start()

        assertTrue(devices.registered.isEmpty())
        assertTrue(logged("push_token_rotation_failed"))

        tokens.deleteResult = true
        registration.sync()

        assertFalse(ids.rotationPending)
        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun aFailedMarkWriteStillRotates() = runTest {
        ids.failRotationWrite = true
        tokens.deleteResult = false
        start()
        sessions.set(SessionState.SignedOut)

        tokens.deleteResult = true
        registration.sync()

        assertEquals(2, tokens.deleteCalls)
    }

    @Test
    fun aFailedMarkClearDoesNotRotateAgain() = runTest {
        ids.rotationPending = true
        ids.failRotationClear = true
        start()

        registration.sync()
        registration.sync()

        assertEquals(1, tokens.deleteCalls)
        assertEquals(listOf(written()), devices.registered)
    }

    @Test
    fun aFetchFinishingAfterUnregisterRotatesTheNewToken() = runTest {
        val gate = CompletableDeferred<Unit>()
        tokens.tokenGate = gate
        start()

        registration.unregister()
        gate.complete(Unit)
        testScheduler.runCurrent()

        assertTrue(devices.registered.isEmpty())
        assertEquals(2, tokens.deleteCalls)
        assertEquals(listOf(true, false), ids.rotationWrites)
    }

    @Test
    fun losingTheAgeBandRotatesTheToken() = runTest {
        start()

        sessions.set(SessionState.NeedsAgeBand(SessionState.Kind.LINKED))

        assertEquals(1, tokens.deleteCalls)
        assertFalse(ids.rotationPending)
    }

    @Test
    fun anUnsupportedSourceNeverRotates() = runTest {
        tokens.isSupported = false
        start()

        sessions.set(SessionState.SignedOut)

        assertEquals(0, tokens.deleteCalls)
        assertTrue(ids.rotationWrites.isEmpty())
    }

    @Test
    fun rotationLogsNeverCarryTheTokenUidOrDeviceId() = runTest {
        start()
        tokens.deleteResult = false
        sessions.set(SessionState.SignedOut)

        assertTrue(logged("push_token_rotation_failed"))
        val text = logs.joinToString { "${it.attributes} ${it.eventName} ${it.operation}" }
        listOf("token-1", "alice-uid", "device-1").forEach { assertFalse(it in text, it) }
    }

    @Test
    fun logsNeverCarryTheTokenUidOrDeviceId() = runTest {
        devices.result = AppResult.Failure(AppError.Unknown)
        start()
        permission.status = NotificationPermission.BLOCKED
        registration.sync()
        registration.unregister()

        assertTrue(logged("push_register_failed"))
        assertTrue(logged("push_device_remove_failed"))
        val text = logs.joinToString { "${it.attributes} ${it.eventName} ${it.operation}" }
        listOf("token-1", "alice-uid", "device-1").forEach { assertFalse(it in text, it) }
    }
}
