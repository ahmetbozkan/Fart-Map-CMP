package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import com.ahmetbozkan.fartmap.core.platform.StorePurchaseResult

/** Answers with the configured results and records each call as `"operation uid …"`. */
class FakePurchasesClient : PurchasesClient {
    val calls = mutableListOf<String>()
    var signInError: AppError? = null
    var products: AppResult<List<StoreProduct>> = AppResult.Success(emptyList())
    var purchaseResult: AppResult<StorePurchaseResult> = AppResult.Success(StorePurchaseResult.COMPLETED)
    var restoreResult: AppResult<Unit> = AppResult.Success(Unit)
    var onPurchase: () -> Unit = {}
    var onRestore: () -> Unit = {}

    override suspend fun signIn(uid: String): AppResult<Unit> {
        calls += "signIn $uid"
        return signInError?.let { AppResult.Failure(it) } ?: AppResult.Success(Unit)
    }

    override suspend fun signOut(): AppResult<Unit> {
        calls += "signOut"
        return AppResult.Success(Unit)
    }

    override suspend fun products(uid: String, offeringId: String): AppResult<List<StoreProduct>> {
        calls += "products $uid $offeringId"
        return products
    }

    override suspend fun purchase(uid: String, offeringId: String, productId: String): AppResult<StorePurchaseResult> {
        calls += "purchase $uid $offeringId $productId"
        onPurchase()
        return purchaseResult
    }

    override suspend fun restore(uid: String): AppResult<Unit> {
        calls += "restore $uid"
        onRestore()
        return restoreResult
    }
}
