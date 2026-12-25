package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.AVATAR_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.profile.FOLLOWING_LIST_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.profile.NewProfile
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileEdit
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.RenameGuard
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.retryListening
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * `users/{uid}` as the owner creates it (DataContracts.md §3.1). The field set is exactly the rules' create set:
 * counters start at 0 (server-written afterwards), the following list starts private (ADR-0012), timestamps are
 * server timestamps. `bio` and `signature_style_id` are optional and not set at creation. No property has a default,
 * so every create field is encoded whatever the serializer's `encodeDefaults` setting is.
 */
@Serializable
internal data class ProfileDto(
    @SerialName("user_id") val userId: String,
    @SerialName("display_name") val displayName: String,
    @SerialName("avatar_id") val avatarId: String,
    @SerialName("follower_count") val followerCount: Int,
    @SerialName("following_count") val followingCount: Int,
    @SerialName("is_following_list_public") val isFollowingListPublic: Boolean,
    @SerialName("created_at") @Serializable(with = BaseTimestampSerializer::class)
    val createdAt: BaseTimestamp,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

internal fun NewProfile.toDto(uid: String) = ProfileDto(
    userId = uid,
    displayName = displayName,
    avatarId = avatarId,
    followerCount = 0,
    followingCount = 0,
    isFollowingListPublic = false,
    createdAt = Timestamp.ServerTimestamp,
    updatedAt = Timestamp.ServerTimestamp,
)

/** An avatar change: exactly the two fields the rules' update allows for it. */
internal data class AvatarUpdate(val avatarId: String, val updatedAt: BaseTimestamp)

/** Pure, so a test pins the field set and the validation: a blank uid or avatar id writes nothing. */
internal fun buildAvatarUpdate(uid: String, avatarId: String): AppResult<AvatarUpdate> = when {
    uid.isBlank() -> AppResult.Failure(AppError.ValidationFailed("uid"))
    avatarId.isBlank() -> AppResult.Failure(AppError.ValidationFailed("avatar_id"))
    else -> AppResult.Success(AvatarUpdate(avatarId = avatarId, updatedAt = Timestamp.ServerTimestamp))
}

/** Whether the profile doc exists, or null (no answer) for a miss served only from the local cache. */
internal fun profileExistsFor(exists: Boolean, fromCache: Boolean): Boolean? = when {
    exists -> true
    fromCache -> null
    else -> false
}

class FirestoreProfileRepository(
    private val firestore: FirestoreProvider,
    private val writes: AppWriteScope,
    private val logger: Logger,
) : ProfileRepository {

    private fun profileDoc(uid: String) = firestore.get().document("users/$uid")

    /**
     * Same contract as the account listener: a cache-only miss is not trusted; errors are logged and retried. Listens
     * with metadata changes, because the server confirming that miss changes only the metadata.
     */
    override fun observeProfileExists(uid: String): Flow<Boolean> = profileDoc(uid)
        .snapshots(includeMetadataChanges = true)
        .mapNotNull { snap -> profileExistsFor(snap.exists, snap.metadata.isFromCache) }
        .retryWhen { failure, attempt ->
            if (failure is CancellationException) return@retryWhen false
            logger.error(
                feature = "profile",
                operation = "observe_profile",
                event = "profile_listen_failed",
                error = FirestoreWriteErrorMapper.map(failure),
                throwable = failure,
            )
            delay(retryDelay(attempt))
            true
        }
        .distinctUntilChanged()

    override fun observePublicProfile(uid: String): Flow<PublicProfile?> = profileDoc(uid).snapshots
        .map { snap -> if (snap.exists) snap.toPublicProfile() else null }
        .publicProfileWithRetry(logger)

    // A malformed or nameless doc can't be shown; the caller falls back. Only the reason is logged, never the uid.
    private fun DocumentSnapshot.toPublicProfile(): PublicProfile? {
        val profile = try {
            data(PublicProfileReadDto.serializer()).toDomain()
        } catch (failure: SerializationException) {
            return publicProfileSkipped(failure::class.simpleName ?: "unknown")
        }
        return profile ?: publicProfileSkipped("blank_name")
    }

    private fun publicProfileSkipped(reason: String): PublicProfile? {
        logger.warn(
            feature = PUBLIC_PROFILE_FEATURE,
            operation = PUBLIC_PROFILE_OPERATION,
            event = "public_profile_skipped",
            error = AppError.ValidationFailed("profile"),
            attributes = mapOf("reason" to reason),
        )
        return null
    }

    override fun createProfile(uid: String, profile: NewProfile): AppResult<Unit> {
        val doc = profileDoc(uid)
        val dto = profile.toDto(uid)
        writes.launchWrite(op = "profile.create") { doc.set(ProfileDto.serializer(), dto) }
        return AppResult.Success(Unit)
    }

    override fun updateAvatar(uid: String, avatarId: String): AppResult<Unit> {
        val update = when (val built = buildAvatarUpdate(uid, avatarId)) {
            is AppResult.Success -> built.value
            is AppResult.Failure -> return built
        }
        val doc = profileDoc(uid)
        writes.launchWrite(op = AVATAR_WRITE_OP) {
            doc.update("avatar_id" to update.avatarId, "updated_at" to update.updatedAt)
        }
        return AppResult.Success(Unit)
    }

    override fun setFollowingListPublic(uid: String, public: Boolean): AppResult<Unit> {
        if (uid.isBlank()) return AppResult.Failure(AppError.ValidationFailed("uid"))
        val doc = profileDoc(uid)
        // Exactly the two fields the rules' update allows for it; the cache shows the switch at once.
        writes.launchWrite(op = FOLLOWING_LIST_WRITE_OP) {
            doc.update("is_following_list_public" to public, "updated_at" to Timestamp.ServerTimestamp)
        }
        return AppResult.Success(Unit)
    }

    @Suppress("SpreadOperator") // a handful of fields, once per save
    override suspend fun saveProfile(uid: String, edit: ProfileEdit): AppResult<Unit> {
        val write = when (val built = buildProfileEdit(uid, edit)) {
            is AppResult.Success -> built.value
            is AppResult.Failure -> return built
        }
        val db = firestore.get()

        val batch = db.batch().update(profileDoc(uid), *write.fields.toTypedArray())
        write.guard?.let { batch.set(privateDoc(uid, RENAME_GUARD), RenameGuardDto.serializer(), it) }
        // Online only (decision 5): wait for the server's verdict, but never forever.
        return try {
            withTimeout(SAVE_TIMEOUT) { batch.commit() }
            AppResult.Success(Unit)
        } catch (timeout: TimeoutCancellationException) {
            logSaveFailed(AppError.Timeout, timeout)
            AppResult.Failure(AppError.Timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) { // any SDK failure becomes a typed result
            val error = FirestoreWriteErrorMapper.map(failure)
            logSaveFailed(error, failure)
            AppResult.Failure(error)
        }
    }

    private fun logSaveFailed(error: AppError, failure: Throwable) {
        logger.warn(
            feature = "profile",
            operation = "save_profile",
            event = "profile_save_failed",
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }

    override fun observeRenameGuard(uid: String): Flow<RenameGuard?> = privateDoc(uid, RENAME_GUARD).snapshots
        .map { snap -> if (snap.exists) snap.data(RenameGuardReadDto.serializer()).toDomain() else null }
        .retryListening(onFailure = { failure -> logListenFailed("rename_guard_listen_failed", failure) })

    override fun observeNameResetNotice(uid: String): Flow<Boolean> = privateDoc(uid, ACCOUNT).snapshots
        .map { snap -> snap.exists && snap.data(NameNoticeReadDto.serializer()).nameResetNotice == true }
        .retryListening(onFailure = { failure -> logListenFailed("name_notice_listen_failed", failure) })

    override fun clearNameResetNotice(uid: String): AppResult<Unit> {
        if (uid.isBlank()) return AppResult.Failure(AppError.ValidationFailed("uid"))
        val doc = privateDoc(uid, ACCOUNT)
        writes.launchWrite(op = "profile.name_notice") { doc.update("name_reset_notice" to false) }
        return AppResult.Success(Unit)
    }

    private fun privateDoc(uid: String, id: String) = firestore.get().document("users/$uid/private/$id")

    // The exception class only: its message can carry the doc path, which holds the uid.
    private fun logListenFailed(event: String, failure: Throwable) {
        logger.error(
            feature = "profile",
            operation = "observe_profile_private",
            event = event,
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }

    private fun retryDelay(attempt: Long): Long =
        (INITIAL_RETRY_MS shl attempt.coerceAtMost(MAX_RETRY_SHIFT).toInt()).coerceAtMost(MAX_RETRY_MS)

    private companion object {
        const val INITIAL_RETRY_MS = 1_000L
        const val MAX_RETRY_MS = 30_000L
        const val MAX_RETRY_SHIFT = 5L
        const val RENAME_GUARD = "rename_guard"
        const val ACCOUNT = "account"
        val SAVE_TIMEOUT = 15.seconds
    }
}
