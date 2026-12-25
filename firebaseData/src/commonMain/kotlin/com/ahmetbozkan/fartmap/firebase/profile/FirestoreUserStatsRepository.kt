package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import dev.gitlive.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/**
 * `user_stats/{uid}` as the triggers write it (DataContracts.md §3.1a, STORY-01-07-04, my-profile decisions 17–18).
 * Read-only on the client. `last_active_day` and `updated_at` are server bookkeeping and not read. Every field
 * defaults, so a doc the server created with fewer fields (or before streaks existed) still decodes.
 */
@Serializable
internal data class UserStatsDto(
    @SerialName("fart_count") val fartCount: Long = 0,
    @SerialName("reactions_received_count") val reactionsReceivedCount: Long = 0,
    @SerialName("days_active_count") val daysActiveCount: Long = 0,
    @SerialName("current_streak") val currentStreak: Long = 0,
    @SerialName("best_streak") val bestStreak: Long = 0,
    @SerialName("last_streak_day") val lastStreakDay: String? = null,
    @SerialName("countries") val countries: List<String> = emptyList(),
    @SerialName("country_count") val countryCount: Long = 0,
)

/** Negative values (an out-of-order removal, for a moment) show as 0; a malformed day reads as no streak day. */
internal fun UserStatsDto.toDomain() = UserStats(
    fartsLogged = fartCount.toDisplayCount(),
    reactionsReceived = reactionsReceivedCount.toDisplayCount(),
    daysActive = daysActiveCount.toDisplayCount(),
    currentStreak = currentStreak.toDisplayCount(),
    bestStreak = bestStreak.toDisplayCount(),
    lastStreakDay = lastStreakDay?.let(LocalDate.Formats.ISO::parseOrNull),
    countries = countries.filter { it.length == 2 }.distinct(),
    countryCount = countryCount.toDisplayCount(),
)

private fun Long.toDisplayCount(): Int = coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

/**
 * What one snapshot means: the doc's stats; zeros when the server confirms there is no doc; nothing for a miss
 * served only from the local cache (it can't tell "no stats" from "not synced yet").
 */
internal fun statsUpdateFor(exists: Boolean, fromCache: Boolean, decode: () -> UserStats): UserStatsUpdate? = when {
    exists -> UserStatsUpdate.Loaded(decode())
    fromCache -> null
    else -> UserStatsUpdate.Loaded(UserStats.ZERO)
}

class FirestoreUserStatsRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : UserStatsRepository {

    override fun observeOwnStats(uid: String): Flow<UserStatsUpdate> =
        // With metadata changes: the server confirming a miss first seen offline changes only the metadata.
        firestore.get().document("$COLLECTION/$uid").snapshots(includeMetadataChanges = true)
            .mapNotNull { snap -> statsUpdateFor(snap.exists, snap.metadata.isFromCache) { snap.toStats() } }
            .catch { failure ->
                if (failure is CancellationException) throw failure
                // The exception class only: its message can carry the doc path, which holds the uid.
                logger.error(
                    feature = FEATURE,
                    operation = OPERATION,
                    event = "user_stats_listen_failed",
                    error = FirestoreWriteErrorMapper.map(failure),
                    attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
                )
                emit(UserStatsUpdate.Failed)
            }
            .distinctUntilChanged()

    // A malformed doc shows zeros rather than failing the tab; only the reason is logged.
    private fun DocumentSnapshot.toStats(): UserStats = try {
        data(UserStatsDto.serializer()).toDomain()
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = OPERATION,
            event = "user_stats_skipped",
            error = AppError.ValidationFailed("user_stats"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        UserStats.ZERO
    }

    private companion object {
        const val COLLECTION = "user_stats"
        const val FEATURE = "profile"
        const val OPERATION = "observe_user_stats"
    }
}
