package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.listenRetryDelay
import com.ahmetbozkan.fartmap.firebase.firestore.retryListening
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The read projection of someone else's `users/{uid}`: only what the client shows (DataContracts.md §3.1). */
@Serializable
internal data class PublicProfileReadDto(
    @SerialName("display_name") val displayName: String = "",
    @SerialName("avatar_id") val avatarId: String = "",
    // Only the server writes it (fart-detail decision 15); absent means not a supporter.
    @SerialName("is_supporter") val isSupporter: Boolean = false,
    // ADR-0012: private unless the owner opts in; absent means private.
    @SerialName("is_following_list_public") val isFollowingListPublic: Boolean = false,
)

/** Null for a blank name: such a doc can't be shown, so the caller falls back. A blank avatar id is null. */
internal fun PublicProfileReadDto.toDomain(): PublicProfile? =
    if (displayName.isBlank()) {
        null
    } else {
        PublicProfile(displayName, avatarId.ifBlank { null }, isSupporter, isFollowingListPublic)
    }

/**
 * The public-profile listener's error handling: logged and retried with backoff, so the flow never ends. The log
 * carries the exception class only, never the throwable: its message can hold the doc path, and the paths read here
 * are the people the caller blocked.
 */
internal fun Flow<PublicProfile?>.publicProfileWithRetry(
    logger: Logger,
    retryDelayMs: (attempt: Long) -> Long = ::listenRetryDelay,
): Flow<PublicProfile?> = retryListening(
    onFailure = { failure ->
        logger.error(
            feature = PUBLIC_PROFILE_FEATURE,
            operation = PUBLIC_PROFILE_OPERATION,
            // Under 28 characters: longer names would be masked as opaque tokens by the redactor.
            event = "public_name_listen_failed",
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    },
    retryDelayMs = retryDelayMs,
)

internal const val PUBLIC_PROFILE_FEATURE = "profile"
internal const val PUBLIC_PROFILE_OPERATION = "observe_public_profile"
