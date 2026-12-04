package com.ahmetbozkan.fartmap.core.domain.notifications

import com.ahmetbozkan.fartmap.core.observability.AppResult

/** The `platform` field of `users/{uid}/devices/{deviceId}` (DataContracts §3.16). */
enum class DevicePlatform { ANDROID, IOS }

/** `users/{uid}/devices/{deviceId}` (DataContracts §3.16, owner-only). The token is never logged. */
interface DeviceTokenRepository {
    /** Full overwrite with a server `updated_at`, launched in AppWriteScope (`device.register`); never awaited. */
    fun register(uid: String, deviceId: String, token: String, platform: DevicePlatform): AppResult<Unit>

    /** Delete launched in AppWriteScope (`device.remove`); never awaited. */
    fun remove(uid: String, deviceId: String): AppResult<Unit>

    /** Delete that suspends until the server confirms; the caller bounds it (sign-out only). */
    suspend fun removeAndWait(uid: String, deviceId: String): AppResult<Unit>
}

/** Install-local push state: the current user's device id (user-scoped), the token-rotation mark (device-scoped). */
interface PushDeviceIdStore {
    /** The stored id (null if there is none), or a failure if the store couldn't be read (logged). */
    suspend fun current(): AppResult<String?>

    /** The stored id, creating a random one first if needed; null if the store failed (logged). */
    suspend fun getOrCreate(): String?

    /** True when the push token must be deleted before any registration. A read failure is false (logged). */
    suspend fun isRotationPending(): Boolean

    /** Sets or clears the mark; a failure is logged and returned. */
    suspend fun setRotationPending(pending: Boolean): AppResult<Unit>
}

/** Keeps this install's device doc in step with the session, permission and token (STORY-01-08-02). */
interface PushDeviceRegistration {
    /** Registers or removes the doc as the current state requires. Never throws. */
    suspend fun sync()

    /** Before a sign-out: removes the doc and the token, bounded; never throws, never fails the sign-out. */
    suspend fun unregister()
}
