package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.PublicStats
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsUpdate
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.isSafeDocId
import dev.gitlive.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/**
 * `public_stats/{uid}` as `onUserStatsWritten` copies it from `user_stats` (other-profiles decision 16; DataContracts).
 * Read-only on the client; every field defaults, so a partial doc still decodes.
 */
@Serializable
internal data class PublicStatsDto(
    @SerialName("fart_count") val fartCount: Long = 0,
    @SerialName("current_streak") val currentStreak: Long = 0,
    @SerialName("best_streak") val bestStreak: Long = 0,
    @SerialName("last_streak_day") val lastStreakDay: String? = null,
    @SerialName("country_count") val countryCount: Long = 0,
)

/** Negative values show as 0; a malformed day reads as no streak day. */
internal fun PublicStatsDto.toDomain() = PublicStats(
    fartsLogged = fartCount.toPublicCount(),
    currentStreak = currentStreak.toPublicCount(),
    bestStreak = bestStreak.toPublicCount(),
    lastStreakDay = lastStreakDay?.let(LocalDate.Formats.ISO::parseOrNull),
    countryCount = countryCount.toPublicCount(),
)

private fun Long.toPublicCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/** Like the owner's stats: the doc; zeros when the server confirms none; nothing for a cache-only miss. */
internal fun publicStatsUpdateFor(exists: Boolean, fromCache: Boolean, decode: () -> PublicStats): PublicStatsUpdate? =
    when {
        exists -> PublicStatsUpdate.Loaded(decode())
        fromCache -> null
        else -> PublicStatsUpdate.Loaded(PublicStats.ZERO)
    }

class FirestorePublicStatsRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : PublicStatsRepository {

    override fun observePublicStats(uid: String): Flow<PublicStatsUpdate> {
        if (!isSafeDocId(uid)) return flowOf(PublicStatsUpdate.Failed)
        // With metadata changes: the server confirming a miss first seen offline changes only the metadata.
        return firestore.get().document("$COLLECTION/$uid").snapshots(includeMetadataChanges = true)
            .mapNotNull { snap -> publicStatsUpdateFor(snap.exists, snap.metadata.isFromCache) { snap.toStats() } }
            .catch { failure ->
                if (failure is CancellationException) throw failure
                // The exception class only: its message can carry the doc path, which holds the uid.
                logger.error(
                    feature = FEATURE,
                    operation = OPERATION,
                    event = "public_stats_listen_failed",
                    error = FirestoreWriteErrorMapper.map(failure),
                    attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
                )
                emit(PublicStatsUpdate.Failed)
            }
            .distinctUntilChanged()
    }

    // A malformed doc shows zeros rather than failing the profile; only the reason is logged.
    private fun DocumentSnapshot.toStats(): PublicStats = try {
        data(PublicStatsDto.serializer()).toDomain()
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = OPERATION,
            event = "public_stats_skipped",
            error = AppError.ValidationFailed("public_stats"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        PublicStats.ZERO
    }

    private companion object {
        const val COLLECTION = "public_stats"
        const val FEATURE = "profile"
        const val OPERATION = "observe_public_stats"
    }
}
