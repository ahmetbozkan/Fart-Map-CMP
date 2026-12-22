package com.ahmetbozkan.fartmap.core.domain.cosmetics

/**
 * The caller's `user_entitlements/{uid}` mirror (DataContracts.md §3.14), written by the server only. [itemIds] are
 * the granted items; [allAccessUntilMillis] is the end of the current subscription period, null without one.
 */
data class Entitlements(val itemIds: Set<String> = emptySet(), val allAccessUntilMillis: Long? = null) {
    fun hasAllAccess(nowMillis: Long): Boolean = allAccessUntilMillis != null && allAccessUntilMillis > nowMillis
}

/**
 * The ids the user may use without a rewarded token, as the rules decide it: granted items, plus every active paid
 * catalog item while all-access runs (monetization-plumbing decision 2). A retired item is never added by all-access.
 */
fun usableItemIds(entitlements: Entitlements, catalog: List<CosmeticItem>, nowMillis: Long): Set<String> =
    if (entitlements.hasAllAccess(nowMillis)) {
        entitlements.itemIds + catalog.filter { it.isActive && !it.isFree }.map { it.id }
    } else {
        entitlements.itemIds
    }
