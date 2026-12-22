package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RevenueCatMappingTest {
    @Test
    fun aSubscriptionIdDropsItsBasePlan() {
        assertEquals("all_access", catalogProductId("all_access:monthly"))
        assertEquals("avatar_gas_monarch", catalogProductId("avatar_gas_monarch"))
    }

    @Test
    fun normalSheetEndingsAreOutcomesNotErrors() {
        assertEquals(StorePurchaseResult.CANCELLED, purchaseOutcome(PurchasesErrorCode.PurchaseCancelledError))
        assertEquals(StorePurchaseResult.PAYMENT_PENDING, purchaseOutcome(PurchasesErrorCode.PaymentPendingError))
        val alreadyBought = PurchasesErrorCode.ProductAlreadyPurchasedError
        assertEquals(StorePurchaseResult.ALREADY_OWNED, purchaseOutcome(alreadyBought))
        assertNull(purchaseOutcome(PurchasesErrorCode.StoreProblemError))
    }

    @Test
    fun sdkErrorsMapToTypedErrors() {
        assertEquals(AppError.NetworkUnavailable, purchasesError(PurchasesErrorCode.OfflineConnectionError))
        assertEquals(AppError.StoreUnavailable, purchasesError(PurchasesErrorCode.PurchaseNotAllowedError))
        assertEquals(AppError.Unknown, purchasesError(PurchasesErrorCode.UnexpectedBackendResponseError))
    }
}
