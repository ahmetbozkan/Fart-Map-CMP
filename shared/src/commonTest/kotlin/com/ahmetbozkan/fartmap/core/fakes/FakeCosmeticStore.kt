package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/**
 * Sells [products] and plays [progress] for every purchase; set a hot flow there to step through one. [bought] records
 * a purchase when it's collected, as in the real store.
 */
class FakeCosmeticStore(products: List<StoreProduct> = emptyList()) : CosmeticStore {
    var products: AppResult<List<StoreProduct>> = AppResult.Success(products)
    override var isAvailable = true
    var progress: Flow<PurchaseProgress> =
        flowOf(PurchaseProgress.InStore, PurchaseProgress.Unlocking, PurchaseProgress.Unlocked)
    var restoreResult: AppResult<Unit> = AppResult.Success(Unit)
    val bought = mutableListOf<PurchaseTarget>()
    var restores = 0
        private set

    /** When set, [products] waits for it (a slow store). */
    var productsGate: CompletableDeferred<Unit>? = null

    /** When set, [restore] waits for it. */
    var restoreGate: CompletableDeferred<Unit>? = null

    override suspend fun products(): AppResult<List<StoreProduct>> {
        productsGate?.await()
        return products
    }

    override fun buy(target: PurchaseTarget): Flow<PurchaseProgress> = flow {
        bought += target
        emitAll(progress)
    }

    override suspend fun restore(): AppResult<Unit> {
        restores++
        restoreGate?.await()
        return restoreResult
    }
}
