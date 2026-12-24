package com.ahmetbozkan.fartmap.core.domain.purchases

private const val MONTHS_PER_YEAR = 12
private const val PERCENT = 100

/** The all-access plans on sale, annual first (`20-store/screens/paywall.md` decision 2). */
fun List<StoreProduct>.allAccessPlans(): List<StoreProduct> =
    listOf(PlanPeriod.ANNUAL, PlanPeriod.MONTHLY).mapNotNull { period -> firstOrNull { it.period == period } }

/**
 * What a year costs less than twelve months, in whole percent rounded down (decision 7). Null when the store gave no
 * amounts, the currencies differ, or there is nothing to save.
 */
fun List<StoreProduct>.annualSavingPercent(): Int? {
    val annual = firstOrNull { it.period == PlanPeriod.ANNUAL }?.amount
    val monthly = firstOrNull { it.period == PlanPeriod.MONTHLY }?.amount
    if (annual == null || monthly == null || annual.currency != monthly.currency) return null
    val twelveMonths = monthly.micros * MONTHS_PER_YEAR
    val saved = twelveMonths - annual.micros
    return if (annual.micros <= 0 || saved <= 0) null else (saved * PERCENT / twelveMonths).toInt().takeIf { it > 0 }
}
