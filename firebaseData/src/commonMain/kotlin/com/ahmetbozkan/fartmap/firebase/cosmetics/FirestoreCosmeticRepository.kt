package com.ahmetbozkan.fartmap.firebase.cosmetics

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.usableItemIds
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Source
import dev.gitlive.firebase.firestore.Timestamp
import dev.gitlive.firebase.firestore.toMilliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * The client's read projection of `cosmetic_items/{id}` (DataContracts.md §3.13). Every field has a default so a
 * missing one decodes; the defaults are never usable (not free, not active, not ad-unlockable). Undeclared fields
 * (`updated_at`, store product ids, `asset_ref`) are ignored.
 */
@Serializable
internal data class CosmeticItemDto(
    @SerialName("type") val type: String = "",
    @SerialName("name") val name: String = "",
    @SerialName("is_free") val isFree: Boolean = false,
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("description") val description: String? = null,
    @SerialName("rewarded_unlockable") val rewardedUnlockable: Boolean = false,
)

/** The id is the document id; an unknown type is not offered. */
internal fun CosmeticItemDto.toDomain(id: String): CosmeticItem? {
    val itemType = CosmeticType.fromWire(type) ?: return null
    return CosmeticItem(
        id = id,
        type = itemType,
        name = name,
        isFree = isFree,
        isActive = isActive,
        sortOrder = sortOrder,
        description = description,
        rewardedUnlockable = rewardedUnlockable,
    )
}

/**
 * The client's read projection of `cosmetic_packs/{id}` (DataContracts.md §3.13a). Defaults are never usable
 * (inactive, no items); store product ids and `updated_at` are ignored.
 */
@Serializable
internal data class CosmeticPackDto(
    @SerialName("name") val name: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("item_ids") val itemIds: List<String> = emptyList(),
    @SerialName("sort_order") val sortOrder: Int = 0,
    @SerialName("is_active") val isActive: Boolean = false,
)

/** The id is the document id. A pack without a name or with fewer than 2 distinct items breaks §3.13a: skipped. */
internal fun CosmeticPackDto.toDomain(id: String): CosmeticPack? {
    if (name.isBlank() || itemIds.toSet().size < MIN_PACK_ITEMS || itemIds.size != itemIds.toSet().size) return null
    return CosmeticPack(
        id = id,
        name = name,
        description = description,
        itemIds = itemIds,
        sortOrder = sortOrder,
        isActive = isActive,
    )
}

private const val MIN_PACK_ITEMS = 2

/** `user_entitlements/{uid}` (DataContracts.md §3.14): the granted items and the all-access subscription. */
@Serializable
internal data class EntitlementsDto(
    @SerialName("items") val items: Map<String, EntitlementGrantDto> = emptyMap(),
    @SerialName("premium_active") val premiumActive: Boolean = false,
    @SerialName("premium_expires_at") @Serializable(with = BaseTimestampSerializer::class)
    val premiumExpiresAt: BaseTimestamp? = null,
)

@Serializable
internal data class EntitlementGrantDto(
    @SerialName("source") val source: String = "",
)

/** As the rules read it: `itemId in items`, and all-access only with both the active flag and an expiry. */
internal fun EntitlementsDto.toDomain(): Entitlements = Entitlements(
    itemIds = items.keys,
    allAccessUntilMillis = (premiumExpiresAt as? Timestamp)?.takeIf { premiumActive }?.toMilliseconds()?.toLong(),
)

/**
 * The usable ids over time ([usableItemIds]). The catalog is read only while all-access runs, and the set shrinks by
 * itself when the paid period ends, even if the lapse never reaches this device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<Entitlements>.usableIds(
    catalog: Flow<List<CosmeticItem>>,
    nowMillis: () -> Long,
): Flow<Set<String>> = transformLatest { entitlements ->
    val until = entitlements.allAccessUntilMillis
    val leftMs = if (until == null) 0 else until - nowMillis()
    if (leftMs > 0) {
        withTimeoutOrNull(leftMs) {
            catalog.collect { emit(usableItemIds(entitlements, it, nowMillis())) }
        }
    }
    emit(entitlements.itemIds)
}.distinctUntilChanged()

/**
 * The entitlements listener's error handling: a failure is reported and retried with backoff (a cancellation is not).
 * Before the first value it emits [closed] (fail closed: paid items show locked; the rules decide anyway). After
 * a value, the last known set stands while retrying, so a transient error never resets what the user picked.
 */
internal fun <T> Flow<T>.failClosedWithRetry(
    closed: T,
    onFailure: (Throwable) -> Unit,
    retryDelayMs: (attempt: Long) -> Long,
): Flow<T> = flow {
    var hasValue = false // per collection
    emitAll(
        onEach { hasValue = true }
            .retryWhen { failure, attempt ->
                if (failure is CancellationException) return@retryWhen false
                onFailure(failure)
                if (!hasValue) emit(closed)
                delay(retryDelayMs(attempt))
                true
            },
    )
}.distinctUntilChanged()

/**
 * Catalog and owned items from Firestore (STORY-01-04-03). Reads only: both are server-written (ADR-0016). The catalog
 * is a handful of docs, read as a whole collection and filtered on the client, so it needs no index.
 */
@OptIn(ExperimentalTime::class)
class FirestoreCosmeticRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
    private val clock: Clock,
) : CosmeticRepository {

    private fun catalogSnapshots(): Flow<List<CosmeticItem>> = firestore.get().collection(CATALOG).snapshots
        .map { snapshot -> snapshot.documents.mapNotNull { it.toItem() } }

    override fun observeCatalog(): Flow<List<CosmeticItem>> = catalogSnapshots()
        .retryWhen { failure, attempt ->
            if (failure is CancellationException) return@retryWhen false
            logFailure("observe_catalog", "cosmetic_catalog_listen_failed", failure)
            delay(retryDelay(attempt))
            true
        }

    override fun observePacks(): Flow<List<CosmeticPack>> = firestore.get().collection(PACKS).snapshots
        .map { snapshot -> snapshot.documents.mapNotNull { it.toPack() } }
        .retryWhen { failure, attempt ->
            if (failure is CancellationException) return@retryWhen false
            logFailure("observe_packs", "cosmetic_packs_listen_failed", failure)
            delay(retryDelay(attempt))
            true
        }

    override fun observeOwnedItemIds(uid: String): Flow<Set<String>> =
        observeEntitlements(uid).usableIds(allAccessCatalog()) { clock.now().toEpochMilliseconds() }

    /** An unreadable catalog counts as empty, so a subscriber still gets the items they bought. */
    private fun allAccessCatalog(): Flow<List<CosmeticItem>> = catalogSnapshots().failClosedWithRetry(
        closed = emptyList(),
        onFailure = { logFailure("observe_all_access", "cosmetic_catalog_listen_failed", it) },
        retryDelayMs = ::retryDelay,
    )

    override fun observeEntitlements(uid: String): Flow<Entitlements> =
        firestore.get().document("$ENTITLEMENTS/$uid").snapshots
            .map { it.toEntitlements() }
            .failClosedWithRetry(
                closed = Entitlements(),
                onFailure = { logFailure("observe_entitlements", "entitlements_listen_failed", it) },
                retryDelayMs = ::retryDelay,
            )

    override suspend fun currentEntitlements(uid: String): AppResult<Entitlements> = try {
        AppResult.Success(firestore.get().document("$ENTITLEMENTS/$uid").get(Source.SERVER).toEntitlements())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") // the SDK throws platform types; every failure becomes typed
        failure: Throwable,
    ) {
        logFailure("current_entitlements", "entitlements_read_failed", failure)
        AppResult.Failure(FirestoreWriteErrorMapper.map(failure))
    }

    private fun DocumentSnapshot.toEntitlements(): Entitlements =
        if (exists) data(EntitlementsDto.serializer()).toDomain() else Entitlements()

    // A malformed catalog doc is skipped, not fatal: one bad item must not empty the pickers. No content is logged.
    private fun DocumentSnapshot.toItem(): CosmeticItem? = try {
        data(CosmeticItemDto.serializer()).toDomain(id)
    } catch (failure: SerializationException) {
        skipped(failure)
    } catch (failure: IllegalArgumentException) {
        skipped(failure)
    }

    private fun skipped(failure: Exception): CosmeticItem? {
        logger.warn(
            feature = FEATURE,
            operation = "observe_catalog",
            event = "cosmetic_doc_skipped",
            error = AppError.ValidationFailed("cosmetic_item"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return null
    }

    // Same for packs; an invalid one (blank name, < 2 distinct items) is skipped too. No content is logged.
    private fun DocumentSnapshot.toPack(): CosmeticPack? = try {
        data(CosmeticPackDto.serializer()).toDomain(id) ?: packSkipped("invalid")
    } catch (failure: SerializationException) {
        packSkipped(failure::class.simpleName)
    } catch (failure: IllegalArgumentException) {
        packSkipped(failure::class.simpleName)
    }

    private fun packSkipped(reason: String?): CosmeticPack? {
        logger.warn(
            feature = FEATURE,
            operation = "observe_packs",
            event = "cosmetic_pack_skipped",
            error = AppError.ValidationFailed("cosmetic_pack"),
            attributes = mapOf("exception" to (reason ?: "unknown")),
        )
        return null
    }

    private fun logFailure(operation: String, event: String, failure: Throwable) {
        logger.error(
            feature = FEATURE,
            operation = operation,
            event = event,
            error = FirestoreWriteErrorMapper.map(failure),
            throwable = failure,
        )
    }

    private fun retryDelay(attempt: Long): Long =
        (INITIAL_RETRY_MS shl attempt.coerceAtMost(MAX_RETRY_SHIFT).toInt()).coerceAtMost(MAX_RETRY_MS)

    private companion object {
        const val CATALOG = "cosmetic_items"
        const val PACKS = "cosmetic_packs"
        const val ENTITLEMENTS = "user_entitlements"
        const val FEATURE = "cosmetics"
        const val INITIAL_RETRY_MS = 1_000L
        const val MAX_RETRY_MS = 30_000L
        const val MAX_RETRY_SHIFT = 5L
    }
}
