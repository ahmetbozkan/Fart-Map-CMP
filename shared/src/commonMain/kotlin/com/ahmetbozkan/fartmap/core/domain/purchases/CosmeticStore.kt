package com.ahmetbozkan.fartmap.core.domain.purchases

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * One product the store sells right now. [price] is the store's own localized text ("₺49,99"), never built here; for a
 * subscription it's the full amount billed each [period]. [period] null is a one-time product. [amount] is the same
 * price as a number, only to compare plans, never to show.
 */
data class StoreProduct(
    val id: String,
    val price: String,
    val period: PlanPeriod?,
    val amount: PriceAmount? = null,
)

/** Millionths of one [currency] unit (ISO 4217), as both stores give it. */
data class PriceAmount(val micros: Long, val currency: String)

/** How often an all-access plan renews (store decision 5). */
enum class PlanPeriod { MONTHLY, ANNUAL }

/** What a purchase should unlock. Item and pack product ids equal the catalog ids (launch-catalog.json). */
sealed interface PurchaseTarget {
    val productId: String

    data class Item(override val productId: String, val type: CosmeticType) : PurchaseTarget

    data class Pack(override val productId: String, val itemIds: Set<String>) : PurchaseTarget

    /** The all-access subscription (ADR-0028); [productId] and [period] come from the offering's [StoreProduct]. */
    data class AllAccess(override val productId: String, val period: PlanPeriod) : PurchaseTarget
}

/** Whether the server mirror already grants the target. An empty pack is never granted (fail closed). */
fun PurchaseTarget.isGrantedBy(entitlements: Entitlements, nowMillis: Long): Boolean = when (this) {
    is PurchaseTarget.Item -> productId in entitlements.itemIds
    is PurchaseTarget.Pack -> itemIds.isNotEmpty() && entitlements.itemIds.containsAll(itemIds)
    is PurchaseTarget.AllAccess -> entitlements.hasAllAccess(nowMillis)
}

/** The steps of one purchase. Only [Unlocked] means the user has it; it comes from the server mirror alone. */
sealed interface PurchaseProgress {
    /** The store's own sheet is up. */
    data object InStore : PurchaseProgress

    /** Paid; waiting for the server to mirror it. */
    data object Unlocking : PurchaseProgress

    /** The mirror is late, so the store was asked to restore; still waiting. */
    data object Restoring : PurchaseProgress

    data object Unlocked : PurchaseProgress

    /** Paid, but the mirror still hasn't arrived. It unlocks by itself later; offer Restore, never a second purchase. */
    data object Delayed : PurchaseProgress

    /** The store waits for the payment (cash, a parent's approval). It unlocks by itself once paid. */
    data object PaymentPending : PurchaseProgress

    /**
     * Nothing was charged: this store account bought it before, maybe on another Fart Map account. Offer Restore, and
     * never run it unasked: it takes the purchases away from the account that has them (decision 8).
     */
    data object AlreadyOwned : PurchaseProgress

    data object Cancelled : PurchaseProgress

    data class Failed(val error: AppError) : PurchaseProgress
}

/**
 * Buying cosmetics and the subscription with real money (ADR-0016). Online-only: nothing is ever queued. The client
 * never grants anything; the owned state always comes from `CosmeticRepository`.
 */
interface CosmeticStore {
    /** What the current offering sells, with live prices. A catalog item missing here can't be bought now. */
    suspend fun products(): AppResult<List<StoreProduct>>

    /** Runs one purchase when collected; completes after a final step. Leaving early never loses a paid purchase. */
    fun buy(target: PurchaseTarget): Flow<PurchaseProgress>

    /** Moves this store account's purchases to the signed-in user (decision 8); the mirror follows by itself. */
    suspend fun restore(): AppResult<Unit>
}
