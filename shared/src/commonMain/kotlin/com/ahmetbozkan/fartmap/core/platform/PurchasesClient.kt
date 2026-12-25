package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult

/** How the store's purchase sheet ended. [COMPLETED] means paid, not owned: ownership comes from the server mirror. */
enum class StorePurchaseResult { COMPLETED, ALREADY_OWNED, PAYMENT_PENDING, CANCELLED }

/**
 * The purchase SDK (RevenueCat) behind domain-safe types. Every call names the Firebase uid it acts for. The
 * implementation refuses one that isn't the user of the last [signIn] (`AuthExpired`), and puts the SDK on that user
 * before the call, so a late call can't act for a previous account.
 * `StoreUnavailable` when this build has no store (no SDK key, iOS until chunk 6) or the store refuses purchases.
 */
interface PurchasesClient {
    /** Whether this build has a store at all. Asking contacts nobody. */
    val isAvailable: Boolean

    /** Starts the SDK for [uid], so purchases finished outside the app are picked up. */
    suspend fun signIn(uid: String): AppResult<Unit>

    /** Forgets the user, including the SDK's cached customer data. Does nothing when the SDK never started. */
    suspend fun signOut(): AppResult<Unit>

    /** The products of [offeringId]; the dashboard's current offering when that id doesn't exist. */
    suspend fun products(uid: String, offeringId: String): AppResult<List<StoreProduct>>

    suspend fun purchase(uid: String, offeringId: String, productId: String): AppResult<StorePurchaseResult>

    suspend fun restore(uid: String): AppResult<Unit>
}

/** A build without a store: buying answers `StoreUnavailable`, everything else in the app works. */
class UnavailablePurchasesClient : PurchasesClient {
    override val isAvailable: Boolean = false

    override suspend fun signIn(uid: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun signOut(): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun products(uid: String, offeringId: String): AppResult<List<StoreProduct>> = unavailable

    override suspend fun purchase(uid: String, offeringId: String, productId: String): AppResult<StorePurchaseResult> =
        unavailable

    override suspend fun restore(uid: String): AppResult<Unit> = unavailable

    private val unavailable = AppResult.Failure(AppError.StoreUnavailable)
}
