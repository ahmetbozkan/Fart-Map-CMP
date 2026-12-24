package com.ahmetbozkan.fartmap.firebase.rewards

import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.retryListening
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.QuerySnapshot
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.toMilliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/** The client's read projection of `rewarded_unlocks/{uid}/tokens/{id}` (DataContracts.md §3.15). */
@Serializable
internal data class UnlockTokenDto(
    @SerialName("item_id") val itemId: String = "",
    @SerialName("expires_at") @Serializable(with = BaseTimestampSerializer::class)
    val expiresAt: BaseTimestamp? = null,
    @SerialName("consumed_by_fart_id") val consumedByFartId: String? = null,
)

internal data class TokenRow(val id: String, val itemId: String, val expiresAtMillis: Long, val isConsumed: Boolean)

/** Null for a doc without an item or an expiry: it could never be redeemed. */
internal fun UnlockTokenDto.toRow(id: String): TokenRow? {
    val expiresAtMillis = (expiresAt as? Timestamp)?.toMilliseconds()?.toLong()
    if (itemId.isBlank() || expiresAtMillis == null) return null
    return TokenRow(id, itemId, expiresAtMillis, isConsumed = consumedByFartId != null)
}

/** A token stops being offered this long before it expires, so the fart still reaches the server in time. */
internal const val EXPIRY_MARGIN_MS = 60_000L

/** The tokens still inside their 24 hours at [nowMillis]; the TTL deletes expired ones only within days. */
internal fun List<TokenRow>.unlocksAt(nowMillis: Long, spent: Set<String>) = RewardedUnlocks(
    filter { it.expiresAtMillis > nowMillis }.map {
        UnlockToken(
            id = it.id,
            itemId = it.itemId,
            expiresAtMillis = it.expiresAtMillis,
            isUsable = !it.isConsumed && it.id !in spent && it.expiresAtMillis - EXPIRY_MARGIN_MS > nowMillis,
        )
    },
)

/** When [unlocksAt] next changes by itself: a token nears its expiry, or expires. */
internal fun List<TokenRow>.nextChangeAfter(nowMillis: Long): Long? =
    flatMap { listOf(it.expiresAtMillis - EXPIRY_MARGIN_MS, it.expiresAtMillis) }.filter { it > nowMillis }.minOrNull()

@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<List<TokenRow>>.toUnlocks(spent: Flow<Set<String>>, nowMillis: () -> Long): Flow<RewardedUnlocks> =
    combine(this, spent) { rows, spentIds -> rows to spentIds }
        .transformLatest { (rows, spentIds) ->
            var now = nowMillis()
            emit(rows.unlocksAt(now, spentIds))
            var next = rows.nextChangeAfter(now)
            while (next != null) {
                delay(next - now)
                now = nowMillis()
                emit(rows.unlocksAt(now, spentIds))
                next = rows.nextChangeAfter(now)
            }
        }
        .distinctUntilChanged()

/** The caller's rewarded-ad tokens. A user has a handful at most, so the whole collection is read. */
@OptIn(ExperimentalTime::class)
class FirestoreRewardedUnlockRepository(
    private val firestore: FirestoreProvider,
    private val spent: SpentUnlockTokens,
    private val logger: Logger,
    private val clock: Clock,
) : RewardedUnlockRepository {

    private fun tokens(uid: String) =
        firestore.get().collection("rewarded_unlocks").document(uid).collection("tokens")

    override fun observeUnlocks(uid: String): Flow<RewardedUnlocks> = tokens(uid).snapshots
        .map { it.toRows() }
        .retryListening(onFailure = { logFailure("observe_unlocks", "unlock_tokens_listen_failed", it) })
        .toUnlocks(spent.ids) { clock.now().toEpochMilliseconds() }

    override suspend fun currentUnlocks(uid: String): AppResult<RewardedUnlocks> = try {
        val rows = tokens(uid).get(Source.SERVER).toRows()
        AppResult.Success(rows.unlocksAt(clock.now().toEpochMilliseconds(), spent.ids.value))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") // the SDK throws platform types; every failure becomes typed
        failure: Throwable,
    ) {
        AppResult.Failure(logFailure("current_unlocks", "unlock_tokens_read_failed", failure))
    }

    private fun QuerySnapshot.toRows(): List<TokenRow> =
        documents.mapNotNull { it.data(UnlockTokenDto.serializer()).toRow(it.id) }

    private fun logFailure(operation: String, event: String, failure: Throwable): AppError {
        val error = FirestoreWriteErrorMapper.map(failure)
        logger.error(
            feature = "rewarded_ads",
            operation = operation,
            event = event,
            error = error,
            throwable = failure,
        )
        return error
    }
}
