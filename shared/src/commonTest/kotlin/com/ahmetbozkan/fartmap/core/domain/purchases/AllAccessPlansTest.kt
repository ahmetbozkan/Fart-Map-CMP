package com.ahmetbozkan.fartmap.core.domain.purchases

import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `20-store/screens/paywall.md` decisions 2, 5, 7 and 9. */
class AllAccessPlansTest {
    private fun plan(period: PlanPeriod?, micros: Long?, currency: String = "USD") =
        StoreProduct("$period", "x", period, micros?.let { PriceAmount(it, currency) })

    private fun saving(annual: Long?, monthly: Long?, monthlyCurrency: String = "USD") =
        listOf(plan(PlanPeriod.MONTHLY, monthly, monthlyCurrency), plan(PlanPeriod.ANNUAL, annual))
            .annualSavingPercent()

    @Test
    fun theSavingIsRoundedDown() {
        assertEquals(37, saving(annual = 14_990_000, monthly = 1_990_000)) // 37.2 %
        assertEquals(49, saving(annual = 12_010_000, monthly = 1_990_000)) // 49.7 %
    }

    @Test
    fun noSavingIsClaimedWhenThereIsNoneOrItCantBeKnown() {
        assertNull(saving(annual = 23_880_000, monthly = 1_990_000))
        assertNull(saving(annual = 30_000_000, monthly = 1_990_000))
        assertNull(saving(annual = 23_870_000, monthly = 1_990_000)) // under one percent
        assertNull(saving(annual = 0, monthly = 1_990_000))
        assertNull(saving(annual = null, monthly = 1_990_000))
        assertNull(saving(annual = 14_990_000, monthly = 1_990_000, monthlyCurrency = "EUR"))
        assertNull(listOf(plan(PlanPeriod.ANNUAL, 14_990_000)).annualSavingPercent())
    }

    @Test
    fun annualComesFirstAndItemsAreNoPlans() {
        val products = listOf(plan(null, 1), plan(PlanPeriod.MONTHLY, 1), plan(PlanPeriod.ANNUAL, 1))

        assertEquals(listOf(PlanPeriod.ANNUAL, PlanPeriod.MONTHLY), products.allAccessPlans().map { it.period })
        assertTrue(listOf(plan(null, 1)).allAccessPlans().isEmpty())
    }

    @Test
    fun prodSellsOnlyWithBothLegalPages() {
        val terms = "https://example.com/terms"
        fun offered(env: AppEnvironment, links: LegalLinks) = AllAccessOffer(env, links).isOffered

        assertFalse(offered(AppEnvironment.PROD, LegalLinks(null, null)))
        assertFalse(offered(AppEnvironment.PROD, LegalLinks(terms, null)))
        assertTrue(offered(AppEnvironment.PROD, LegalLinks(terms, "https://example.com/privacy")))
        assertTrue(offered(AppEnvironment.DEV, LegalLinks(null, null)))
        assertFailsWith<IllegalArgumentException> { LegalLinks("http://example.com", null) }
    }
}
