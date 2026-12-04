package com.ahmetbozkan.fartmap.firebase.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.domain.notifications.DeviceTokenRepository
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException

/** A device registration as written (DataContracts §3.16). */
@Serializable
internal data class DeviceDto(
    @SerialName("fcm_token") val fcmToken: String,
    val platform: String,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

internal object DeviceDocs {
    /** The rules' limit for `fcm_token`. */
    const val MAX_TOKEN_LENGTH = 4096

    fun device(token: String, platform: DevicePlatform): DeviceDto =
        DeviceDto(fcmToken = token, platform = platform.name, updatedAt = Timestamp.ServerTimestamp)
}

/**
 * `users/{uid}/devices/{deviceId}`. Register and remove go through [AppWriteScope] and work offline; only
 * [removeAndWait] (sign-out) awaits the server. The token is never logged.
 */
class FirestoreDeviceTokenRepository(
    private val firestore: FirestoreProvider,
    private val writes: AppWriteScope,
) : DeviceTokenRepository {

    override fun register(uid: String, deviceId: String, token: String, platform: DevicePlatform): AppResult<Unit> {
        val error = invalid(uid, deviceId) ?: invalidToken(token)
        if (error != null) return AppResult.Failure(error)
        val db = firestore.get()
        val ref = ref(uid, deviceId)
        val dto = DeviceDocs.device(token, platform)
        writes.launchWrite(op = "device.register") { db.batch().set(ref, DeviceDto.serializer(), dto).commit() }
        return AppResult.Success(Unit)
    }

    override fun remove(uid: String, deviceId: String): AppResult<Unit> {
        invalid(uid, deviceId)?.let { return AppResult.Failure(it) }
        val db = firestore.get()
        val ref = ref(uid, deviceId)
        writes.launchWrite(op = "device.remove") { db.batch().delete(ref).commit() }
        return AppResult.Success(Unit)
    }

    override suspend fun removeAndWait(uid: String, deviceId: String): AppResult<Unit> {
        invalid(uid, deviceId)?.let { return AppResult.Failure(it) }
        return try {
            ref(uid, deviceId).delete()
            AppResult.Success(Unit)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; the caller logs the typed error
            failure: Throwable,
        ) {
            AppResult.Failure(FirestoreWriteErrorMapper.map(failure))
        }
    }

    private fun ref(uid: String, deviceId: String) =
        firestore.get().collection("users").document(uid).collection("devices").document(deviceId)

    private fun invalid(uid: String, deviceId: String): AppError? = when {
        uid.isBlank() -> AppError.ValidationFailed("uid")
        deviceId.isBlank() -> AppError.ValidationFailed("device_id")
        else -> null
    }

    private fun invalidToken(token: String): AppError? = AppError.ValidationFailed("fcm_token")
        .takeIf { token.isBlank() || token.length > DeviceDocs.MAX_TOKEN_LENGTH }
}
