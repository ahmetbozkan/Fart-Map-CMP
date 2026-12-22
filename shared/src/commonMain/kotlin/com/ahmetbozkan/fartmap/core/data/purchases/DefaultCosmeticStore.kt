package com.ahmetbozkan.fartmap.core.data.purchases

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.domain.purchases.isGrantedBy
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import com.ahmetbozkan.fartmap.core.platform.StorePurchaseResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * [CosmeticStore] over the purchase SDK. After the store reports a payment, only the `user_entitlements` mirror ends
 * the wait: a late mirror triggers one restore (the SDK posts the receipts again), then [PurchaseProgress.Delayed].
 */
@OptIn(ExperimentalTime::class)
@Suppress("LongParameterList") // constructor injection; every dependency is one contract
class DefaultCosmeticStore(
    private val sessions: SessionRepository,
    private val purchases: PurchasesClient,
    private val cosmetics: CosmeticRepository,
    private val config: RemoteConfig,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
    private val clock: Clock,
) : CosmeticStore {

    override suspend fun products(): AppResult<List<StoreProduct>> =
        online { uid -> purchases.products(uid, offeringId()) }

    override suspend fun restore(): AppResult<Unit> = online { uid ->
        purchases.restore(uid).also { if (it is AppResult.Failure) logRestoreFailed(it.error) }
    }

    override fun buy(target: PurchaseTarget): Flow<PurchaseProgress> = flow {
        analytics.track(AnalyticsEvent.PurchaseStarted(target))
        emit(PurchaseProgress.InStore)
        var buyer: String? = null
        val result = online { uid ->
            buyer = uid
            purchases.purchase(uid, offeringId(), target.productId)
        }
        val uid = buyer
        when {
            result is AppResult.Failure -> {
                analytics.track(AnalyticsEvent.PurchaseFailed(target, result.error.category))
                emit(PurchaseProgress.Failed(result.error))
            }
            result is AppResult.Success && uid != null -> onStoreResult(uid, target, result.value)
        }
    }

    private suspend fun FlowCollector<PurchaseProgress>.onStoreResult(
        uid: String,
        target: PurchaseTarget,
        result: StorePurchaseResult,
    ) {
        when (result) {
            StorePurchaseResult.CANCELLED -> {
                analytics.track(AnalyticsEvent.PurchaseFailed(target, "cancelled"))
                emit(PurchaseProgress.Cancelled)
            }
            StorePurchaseResult.PAYMENT_PENDING -> {
                analytics.track(AnalyticsEvent.PurchaseFailed(target, "payment_pending"))
                emit(PurchaseProgress.PaymentPending)
            }
            StorePurchaseResult.COMPLETED -> {
                analytics.track(AnalyticsEvent.PurchaseCompleted(target, "completed"))
                emit(PurchaseProgress.Unlocking)
                if (awaitMirror(uid, target)) emit(PurchaseProgress.Unlocked) else restoreAndWait(uid, target)
            }
            StorePurchaseResult.ALREADY_OWNED -> {
                analytics.track(AnalyticsEvent.PurchaseFailed(target, "already_owned"))
                emit(PurchaseProgress.AlreadyOwned)
            }
        }
    }

    private suspend fun FlowCollector<PurchaseProgress>.restoreAndWait(uid: String, target: PurchaseTarget) {
        emit(PurchaseProgress.Restoring)
        // `restore()` acts for the user signed in now. After an account switch it must not pull purchases back to
        // the old one, so the buyer's own purchase is left to the webhook.
        if (activeUid() == uid) restore()
        if (awaitMirror(uid, target)) {
            emit(PurchaseProgress.Unlocked)
        } else {
            logger.error(
                feature = FEATURE,
                operation = "await_mirror",
                event = "purchase_mirror_late",
                error = AppError.Timeout,
            )
            emit(PurchaseProgress.Delayed)
        }
    }

    private suspend fun awaitMirror(uid: String, target: PurchaseTarget): Boolean =
        withTimeoutOrNull(MIRROR_TIMEOUT) {
            cosmetics.observeEntitlements(uid).first { target.isGrantedBy(it, clock.now().toEpochMilliseconds()) }
        } != null

    private suspend fun <T> online(call: suspend (uid: String) -> AppResult<T>): AppResult<T> {
        val uid = activeUid()
        return when {
            uid == null -> AppResult.Failure(AppError.AuthExpired)
            !network.isOnline() -> AppResult.Failure(AppError.NetworkUnavailable)
            else -> call(uid)
        }
    }

    private fun activeUid(): String? = (sessions.session.value as? SessionState.Active)?.uid

    private fun offeringId(): String = config.get(RemoteConfigKeys.OfferingId)

    private fun logRestoreFailed(error: AppError) =
        logger.warn(feature = FEATURE, operation = "restore", event = "purchase_restore_failed", error = error)

    internal companion object {
        /** The webhook usually lands within a few seconds; a cold function start can take longer. */
        val MIRROR_TIMEOUT = 20.seconds
        private const val FEATURE = "purchases"
    }
}
