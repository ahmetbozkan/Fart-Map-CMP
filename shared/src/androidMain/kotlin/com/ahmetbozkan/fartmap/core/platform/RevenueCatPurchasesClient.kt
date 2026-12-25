package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PriceAmount
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.map
import com.revenuecat.purchases.kmp.LogLevel
import com.revenuecat.purchases.kmp.Purchases
import com.revenuecat.purchases.kmp.PurchasesConfiguration
import com.revenuecat.purchases.kmp.ktx.awaitLogIn
import com.revenuecat.purchases.kmp.ktx.awaitLogOut
import com.revenuecat.purchases.kmp.ktx.awaitOfferings
import com.revenuecat.purchases.kmp.ktx.awaitPurchase
import com.revenuecat.purchases.kmp.ktx.awaitRestore
import com.revenuecat.purchases.kmp.models.Package
import com.revenuecat.purchases.kmp.models.Period
import com.revenuecat.purchases.kmp.models.PeriodUnit
import com.revenuecat.purchases.kmp.models.ProductType
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode
import com.revenuecat.purchases.kmp.models.PurchasesException
import com.revenuecat.purchases.kmp.models.PurchasesTransactionException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * [PurchasesClient] on RevenueCat. The SDK starts lazily, with the first signed-in user, so it never creates an
 * anonymous customer of its own for a normal start. [identity] covers the user switch and the call after it, so
 * another account can't slip in while the store sheet is up. The uid is never logged, and the SDK's own logs are cut to
 * errors in prod.
 */
internal class RevenueCatPurchasesClient(
    private val apiKey: String,
    private val environment: AppEnvironment,
    private val logger: Logger,
) : PurchasesClient {

    override val isAvailable: Boolean = true

    private val identity = Mutex()

    /** The user of the last [signIn], even when the SDK couldn't switch yet (offline). Only touched under [identity]. */
    private var user: String? = null

    override suspend fun signIn(uid: String): AppResult<Unit> = identity.withLock {
        user = uid
        guarded("sign_in") {
            switchTo(uid)
            AppResult.Success(Unit)
        }
    }

    override suspend fun signOut(): AppResult<Unit> = identity.withLock {
        user = null
        guarded("sign_out") {
            if (Purchases.isConfigured && !Purchases.sharedInstance.isAnonymous) Purchases.sharedInstance.awaitLogOut()
            AppResult.Success(Unit)
        }
    }

    override suspend fun products(uid: String, offeringId: String): AppResult<List<StoreProduct>> =
        asUser(uid, "products") { sdk -> sdk.packages(offeringId).map { all -> all.mapNotNull(::toStoreProduct) } }

    override suspend fun purchase(uid: String, offeringId: String, productId: String): AppResult<StorePurchaseResult> =
        asUser(uid, "purchase") { sdk ->
            when (val packages = sdk.packages(offeringId)) {
                is AppResult.Failure -> packages
                is AppResult.Success -> {
                    val match = packages.value.firstOrNull { it.appProductId() == productId }
                    if (match == null) notPossible("not_in_offering") else sdk.buy(match)
                }
            }
        }

    override suspend fun restore(uid: String): AppResult<Unit> = asUser(uid, "restore") { sdk ->
        sdk.awaitRestore()
        AppResult.Success(Unit)
    }

    private suspend fun Purchases.buy(item: Package): AppResult<StorePurchaseResult> = try {
        awaitPurchase(item)
        AppResult.Success(StorePurchaseResult.COMPLETED)
    } catch (failure: PurchasesTransactionException) {
        val outcome = if (failure.userCancelled) StorePurchaseResult.CANCELLED else purchaseOutcome(failure.code)
        if (outcome == null) throw failure
        AppResult.Success(outcome)
    } catch (
        @Suppress("SwallowedException") // logged by notPossible; the exception says only "no current Activity"
        noActivity: IllegalStateException,
    ) {
        // The user left the app while the offering loaded: the SDK has no started Activity to attach Play's sheet to.
        notPossible("no_activity")
    }

    private fun notPossible(reason: String): AppResult.Failure {
        logger.warn(
            feature = FEATURE,
            operation = "purchase",
            event = "purchase_not_possible",
            error = AppError.StoreUnavailable,
            attributes = mapOf("reason" to reason),
        )
        return AppResult.Failure(AppError.StoreUnavailable)
    }

    private suspend fun Purchases.packages(offeringId: String): AppResult<List<Package>> {
        val offerings = awaitOfferings()
        val offering = offerings[offeringId] ?: offerings.current
        if (offering == null) {
            logger.error(
                feature = FEATURE,
                operation = "offerings",
                event = "offering_missing",
                error = AppError.StoreUnavailable,
            )
            return AppResult.Failure(AppError.StoreUnavailable)
        }
        return AppResult.Success(offering.availablePackages)
    }

    private fun toStoreProduct(item: Package): StoreProduct? {
        val sold = item.storeProduct
        val amount = PriceAmount(sold.price.amountMicros, sold.price.currencyCode)
        val product = storeProduct(sold.id, sold.price.formatted, item.isSubscription(), sold.period)
            ?.copy(amount = amount)
        if (product == null) {
            logger.error(
                feature = FEATURE,
                operation = "products",
                event = "subscription_period_unsupported",
                error = AppError.StoreUnavailable,
            )
        }
        return product
    }

    private suspend fun <T> asUser(
        uid: String,
        operation: String,
        block: suspend (Purchases) -> AppResult<T>,
    ): AppResult<T> = identity.withLock {
        if (user != uid) return@withLock AppResult.Failure(AppError.AuthExpired)
        guarded(operation) {
            switchTo(uid)
            block(Purchases.sharedInstance)
        }
    }

    private suspend fun switchTo(uid: String) {
        if (!Purchases.isConfigured) {
            Purchases.logLevel = if (environment == AppEnvironment.DEV) LogLevel.INFO else LogLevel.ERROR
            Purchases.configure(PurchasesConfiguration(apiKey) { appUserId = uid })
        } else if (Purchases.sharedInstance.appUserID != uid) {
            Purchases.sharedInstance.awaitLogIn(uid)
        }
    }

    // The SDK expects the main thread for its store UI and calls back there.
    private suspend fun <T> guarded(operation: String, block: suspend () -> AppResult<T>): AppResult<T> =
        withContext(Dispatchers.Main) {
            try {
                block()
            } catch (failure: PurchasesException) {
                val error = purchasesError(failure.code)
                logger.warn(
                    feature = FEATURE,
                    operation = operation,
                    event = "purchases_sdk_failed",
                    error = error,
                    attributes = mapOf("code" to failure.code.name),
                )
                AppResult.Failure(error)
            }
        }

    private companion object {
        const val FEATURE = "purchases"
    }
}

private fun Package.isSubscription() = storeProduct.type == ProductType.SUBS

private fun Package.appProductId() = appProductId(storeProduct.id, isSubscription())

/**
 * A one-time product goes by its catalog id. A subscription keeps Play's whole `product:base-plan`: both all-access
 * plans are base plans of one Play subscription, so the product part alone can't tell monthly from annual.
 */
internal fun appProductId(storeId: String, isSubscription: Boolean): String =
    if (isSubscription) storeId else storeId.substringBefore(':')

/** Null for a subscription with a period the app doesn't sell: without its period it would pass for a one-time price. */
internal fun storeProduct(storeId: String, price: String, isSubscription: Boolean, period: Period?): StoreProduct? {
    val plan = if (isSubscription) period?.let(::planPeriod) ?: return null else null
    return StoreProduct(id = appProductId(storeId, isSubscription), price = price, period = plan)
}

/** Null for a period the app doesn't sell. */
internal fun planPeriod(period: Period): PlanPeriod? = when (period.unit to period.value) {
    PeriodUnit.MONTH to 1 -> PlanPeriod.MONTHLY
    PeriodUnit.YEAR to 1, PeriodUnit.MONTH to MONTHS_PER_YEAR -> PlanPeriod.ANNUAL
    else -> null
}

private const val MONTHS_PER_YEAR = 12

/** Purchase "errors" that are normal ways for the sheet to end; null for a real failure. */
internal fun purchaseOutcome(code: PurchasesErrorCode): StorePurchaseResult? = when (code) {
    PurchasesErrorCode.PurchaseCancelledError -> StorePurchaseResult.CANCELLED
    PurchasesErrorCode.PaymentPendingError -> StorePurchaseResult.PAYMENT_PENDING
    PurchasesErrorCode.ProductAlreadyPurchasedError,
    PurchasesErrorCode.ReceiptAlreadyInUseError,
    PurchasesErrorCode.PurchaseBelongsToOtherUser,
    -> StorePurchaseResult.ALREADY_OWNED
    else -> null
}

internal fun purchasesError(code: PurchasesErrorCode): AppError = when (code) {
    PurchasesErrorCode.NetworkError,
    PurchasesErrorCode.OfflineConnectionError,
    -> AppError.NetworkUnavailable
    PurchasesErrorCode.ProductRequestTimedOut -> AppError.Timeout
    PurchasesErrorCode.PurchaseNotAllowedError,
    PurchasesErrorCode.ProductNotAvailableForPurchaseError,
    PurchasesErrorCode.StoreProblemError,
    PurchasesErrorCode.ConfigurationError,
    PurchasesErrorCode.InvalidCredentialsError,
    PurchasesErrorCode.UnsupportedError,
    -> AppError.StoreUnavailable
    PurchasesErrorCode.OperationAlreadyInProgressError -> AppError.Conflict
    else -> AppError.Unknown
}
