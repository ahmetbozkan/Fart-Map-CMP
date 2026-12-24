package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.packStatus
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * The target as the server sees it now. A null [status] means missing (unknown, or retired and not owned). [item] is
 * set for an item, [purchase] for anything that can be bought. [unlocks] is null until the ad tokens have loaded.
 */
internal data class ResolvedTarget(
    val status: CosmeticStatus?,
    val preview: UnlockPreview? = null,
    val item: CosmeticItem? = null,
    val purchase: PurchaseTarget? = null,
    val unlocks: RewardedUnlocks? = null,
)

/**
 * Resolves [target] with the same rules as the pickers and the Store ([cosmeticStatus], [packStatus]), and like them
 * falls back to the bundled starter items while there is no catalog. [entitlements] matter to a pack only: they tell
 * what was bought from what is included, and while [hasAllAccess] no pack is for sale.
 */
@Suppress("LongParameterList") // one per server source
internal fun resolveTarget(
    target: UnlockTarget,
    catalog: List<CosmeticItem>,
    owned: Set<String>,
    packs: List<CosmeticPack>,
    unlocks: RewardedUnlocks?,
    entitlements: Entitlements? = null,
    hasAllAccess: Boolean = false,
): ResolvedTarget = when (target) {
    is UnlockTarget.Item ->
        resolveItem(catalog.ifEmpty { StarterCosmetics.items }.firstOrNull { it.id == target.id }, owned, unlocks)
    is UnlockTarget.Pack -> {
        val pack = resolvePack(
            pack = packs.firstOrNull { it.id == target.id },
            catalog = catalog,
            owned = owned,
            bought = entitlements?.itemIds ?: owned,
        )
        if (hasAllAccess && pack.status == CosmeticStatus.LOCKED) pack.copy(status = CosmeticStatus.OWNED) else pack
    }
}

private fun resolveItem(item: CosmeticItem?, owned: Set<String>, unlocks: RewardedUnlocks?): ResolvedTarget {
    val status = item?.let { cosmeticStatus(it, owned) } ?: return ResolvedTarget(status = null)
    return ResolvedTarget(
        status = status,
        preview = UnlockPreview(id = item.id, itemType = item.type, name = item.name, description = item.description),
        item = item,
        purchase = PurchaseTarget.Item(item.id, item.type),
        unlocks = unlocks,
    )
}

private fun resolvePack(
    pack: CosmeticPack?,
    catalog: List<CosmeticItem>,
    owned: Set<String>,
    bought: Set<String>,
): ResolvedTarget {
    val status = pack?.let { packStatus(it, owned) }
    if (pack == null || (!pack.isActive && status != CosmeticStatus.OWNED)) return ResolvedTarget(status = null)
    val byId = catalog.associateBy { it.id }
    val entries = pack.itemIds.mapNotNull { byId[it] }.map {
        PackEntry(it.id, it.type, it.name, isOwned = it.id in owned, isIncluded = it.id in owned && it.id !in bought)
    }
    return ResolvedTarget(
        status = status,
        preview = UnlockPreview(pack.id, itemType = null, pack.name, pack.description, entries),
        purchase = PurchaseTarget.Pack(pack.id, pack.itemIds.toSet()),
    )
}

/** [atMillis] as "18:40" in [zone]; everything the sheet shows lies within the next 24 hours. */
@OptIn(ExperimentalTime::class)
internal fun clockTime(atMillis: Long, nowMillis: Long, zone: TimeZone): ClockTime {
    val at = Instant.fromEpochMilliseconds(atMillis).toLocalDateTime(zone)
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(zone).date
    return ClockTime(text = LocalTime(at.hour, at.minute).toString(), isTomorrow = at.date > today)
}
