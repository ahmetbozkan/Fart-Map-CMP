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
    if (annual == null || monthly == null) return null
    return savingPercent(bundle = annual, parts = List(MONTHS_PER_YEAR) { monthly })
}

/**
 * What the pack [packId] costs less than [itemIds] one by one, in whole percent rounded down
 * (`20-store/screens/starter-pack.md` decision 2). Null when an amount is missing or there is nothing to save.
 */
fun List<StoreProduct>.packSavingPercent(packId: String, itemIds: Collection<String>): Int? {
    fun amountOf(id: String) = firstOrNull { it.id == id && it.period == null }?.amount
    val items = itemIds.mapNotNull(::amountOf)
    return amountOf(packId)?.takeIf { items.size == itemIds.size }?.let { savingPercent(bundle = it, parts = items) }
}

private fun savingPercent(bundle: PriceAmount, parts: List<PriceAmount>): Int? {
    val amounts = parts + bundle
    if (amounts.any { it.micros <= 0 || it.currency != bundle.currency }) return null
    val separately = parts.sumOf { it.micros }
    val saved = separately - bundle.micros
    return if (saved <= 0) null else (saved * PERCENT / separately).toInt().takeIf { it > 0 }
}
