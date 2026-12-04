package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.domain.notifications.DeviceTokenRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceIdStore
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

class FakePushTokenSource : PushTokenSource {
    override var isSupported = true
    override val platform = DevicePlatform.ANDROID
    var token: String? = "token-1"
    var deleteCalls = 0

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 8)
    override val tokenChanges: Flow<Unit> = changes

    fun emitChange() {
        changes.tryEmit(Unit)
    }

    /** Set to hold `token` until the test completes it. */
    var tokenGate: CompletableDeferred<Unit>? = null

    override suspend fun token(): String? {
        tokenGate?.await()
        return token
    }

    var deleteResult = true

    /** Set to hold `deleteToken` until the test completes it. */
    var deleteGate: CompletableDeferred<Unit>? = null

    override suspend fun deleteToken(): Boolean {
        deleteCalls++
        deleteGate?.await()
        return deleteResult
    }
}

data class Registration(val uid: String, val deviceId: String, val token: String, val platform: DevicePlatform)

class FakeDeviceTokenRepository : DeviceTokenRepository {
    val registered = mutableListOf<Registration>()
    val removed = mutableListOf<Pair<String, String>>()
    val removedAndWaited = mutableListOf<Pair<String, String>>()
    var result: AppResult<Unit> = AppResult.Success(Unit)

    /** Set to hold `removeAndWait` until the test completes it. */
    var removeGate: CompletableDeferred<Unit>? = null

    override fun register(uid: String, deviceId: String, token: String, platform: DevicePlatform): AppResult<Unit> {
        registered += Registration(uid, deviceId, token, platform)
        return result
    }

    override fun remove(uid: String, deviceId: String): AppResult<Unit> {
        removed += uid to deviceId
        return result
    }

    override suspend fun removeAndWait(uid: String, deviceId: String): AppResult<Unit> {
        removedAndWaited += uid to deviceId
        removeGate?.await()
        return result
    }
}

class FakePushDeviceIdStore : PushDeviceIdStore {
    var id: String? = null
    var failCreate = false
    var created = 0
    var failCurrent = false

    override suspend fun current(): AppResult<String?> =
        if (failCurrent) AppResult.Failure(AppError.Unknown) else AppResult.Success(id)

    override suspend fun getOrCreate(): String? {
        if (failCreate) return null
        return id ?: "device-${++created}".also { id = it }
    }

    var rotationPending = false
    var failRotationWrite = false
    var failRotationClear = false
    val rotationWrites = mutableListOf<Boolean>()

    override suspend fun isRotationPending() = rotationPending

    override suspend fun setRotationPending(pending: Boolean): AppResult<Unit> {
        rotationWrites += pending
        if (failRotationWrite || (failRotationClear && !pending)) return AppResult.Failure(AppError.Unknown)
        rotationPending = pending
        return AppResult.Success(Unit)
    }
}

class FakePushDeviceRegistration : PushDeviceRegistration {
    var syncs = 0
    var unregisters = 0
    var onUnregister: () -> Unit = {}

    override suspend fun sync() {
        syncs++
    }

    override suspend fun unregister() {
        unregisters++
        onUnregister()
    }
}
