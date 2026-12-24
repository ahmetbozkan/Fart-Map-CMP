package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.revenuecat.purchases.kmp.models.Period
import com.revenuecat.purchases.kmp.models.PeriodUnit
import com.revenuecat.purchases.kmp.models.PurchasesErrorCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RevenueCatMappingTest {
    @Test
    fun aSubscriptionKeepsItsBasePlanSoTheTwoPlansStayApart() {
        assertEquals("all_access:monthly", appProductId("all_access:monthly", isSubscription = true))
        assertEquals("all_access:annual", appProductId("all_access:annual", isSubscription = true))
    }

    @Test
    fun aOneTimeProductGoesByItsCatalogId() {
        assertEquals("avatar_gas_monarch", appProductId("avatar_gas_monarch", isSubscription = false))
        assertEquals("avatar_gas_monarch", appProductId("avatar_gas_monarch:buy", isSubscription = false))
    }

    @Test
    fun onlyMonthlyAndAnnualPeriodsAreSold() {
        assertEquals(PlanPeriod.MONTHLY, planPeriod(Period(1, PeriodUnit.MONTH)))
        assertEquals(PlanPeriod.ANNUAL, planPeriod(Period(1, PeriodUnit.YEAR)))
        assertEquals(PlanPeriod.ANNUAL, planPeriod(Period(12, PeriodUnit.MONTH)))
        assertNull(planPeriod(Period(1, PeriodUnit.WEEK)))
        assertNull(planPeriod(Period(3, PeriodUnit.MONTH)))
    }

    @Test
    fun aSubscriptionWithoutASoldPeriodIsDroppedNeverShownAsAOneTimePrice() {
        val yearly = Period(1, PeriodUnit.YEAR)
        assertEquals(
            StoreProduct("all_access:annual", "$1", PlanPeriod.ANNUAL),
            storeProduct("all_access:annual", "$1", isSubscription = true, period = yearly),
        )
        assertNull(storeProduct("all_access:weekly", "$1", isSubscription = true, period = Period(1, PeriodUnit.WEEK)))
        assertNull(storeProduct("all_access:odd", "$1", isSubscription = true, period = null))
        assertEquals(
            StoreProduct("pack_starter", "$1", period = null),
            storeProduct("pack_starter", "$1", isSubscription = false, period = null),
        )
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
