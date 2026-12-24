package com.ahmetbozkan.fartmap.feature.store.domain

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.catalogOrder
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.packStatus
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.tokensByItem

/** What an item or pack says in the Store. Display only: the server decides on every write. */
enum class ShelfLabel {
    /** Shows its price, or a lock without one. */
    LOCKED,

    /** Still for sale, with an unused ad unlock. */
    ONE_FART,

    /** Usable while all-access runs. */
    INCLUDED,

    /** Bought: it stays after a subscription ends. */
    OWNED,
    FREE,
}

data class ShelfItem(val item: CosmeticItem, val label: ShelfLabel, val isWorn: Boolean = false)

/** [items] are the pack's items the catalog knows, in pack order; [ownedCount] of the pack's items are usable. */
data class ShelfPack(val pack: CosmeticPack, val items: List<CosmeticItem>, val ownedCount: Int, val label: ShelfLabel)

/** Everything the Store lists for one user, as the server says it now. */
data class ShelfSources(
    val catalog: List<CosmeticItem>,
    val owned: Set<String>,
    val entitlements: Entitlements = Entitlements(),
    val hasAllAccess: Boolean = false,
    val unlocks: RewardedUnlocks = RewardedUnlocks(),
    val wornAvatarId: String? = null,
)

/**
 * One section in [catalogOrder], with the pickers' status rule ([cosmeticStatus]). When nothing is usable (no catalog
 * yet, offline first run), the bundled starter items are added, so a section is never empty.
 */
fun shelfItems(sources: ShelfSources, type: CosmeticType): List<ShelfItem> {
    val oneFart = tokensByItem(sources.unlocks, sources.catalog, sources.owned).keys
    val listed = sources.catalog
        .filter { it.type == type }
        .mapNotNull { item ->
            val label = when (cosmeticStatus(item, sources.owned)) {
                null -> return@mapNotNull null
                CosmeticStatus.FREE -> ShelfLabel.FREE
                CosmeticStatus.OWNED -> sources.usableLabel(setOf(item.id))
                CosmeticStatus.LOCKED -> if (item.id in oneFart) ShelfLabel.ONE_FART else ShelfLabel.LOCKED
            }
            ShelfItem(item, label, isWorn = item.id == sources.wornAvatarId)
        }
    val starters = if (listed.any { it.label.rank > 0 }) emptyList() else StarterCosmetics.items.filter { it.type == type }
    val starterIds = starters.map { it.id }.toSet()
    val bundled = starters.map { ShelfItem(it, ShelfLabel.FREE, isWorn = it.id == sources.wornAvatarId) }
    return (bundled + listed.filterNot { it.item.id in starterIds }).sortedWith(compareBy(catalogOrder) { it.item })
}

/** Active packs in sort order then id, each with [packStatus]. A subscriber is never sold one (decision 5). */
fun shelfPacks(packs: List<CosmeticPack>, sources: ShelfSources): List<ShelfPack> {
    val byId = sources.catalog.associateBy { it.id }
    return packs
        .filter { it.isActive }
        .sortedWith(compareBy<CosmeticPack> { it.sortOrder }.thenBy { it.id })
        .map { pack ->
            ShelfPack(
                pack = pack,
                items = pack.itemIds.mapNotNull { byId[it] },
                ownedCount = pack.itemIds.count { it in sources.owned },
                label = when (packStatus(pack, sources.owned)) {
                    CosmeticStatus.LOCKED -> if (sources.hasAllAccess) ShelfLabel.INCLUDED else ShelfLabel.LOCKED
                    else -> sources.usableLabel(pack.itemIds.toSet())
                },
            )
        }
}

private fun ShelfSources.usableLabel(ids: Set<String>): ShelfLabel =
    if (hasAllAccess && !entitlements.itemIds.containsAll(ids)) ShelfLabel.INCLUDED else ShelfLabel.OWNED

/** Where a label sorts (store decision 4): what's for sale first, then what the user paid for, then the free ones. */
private val ShelfLabel.rank: Int
    get() = when (this) {
        ShelfLabel.LOCKED, ShelfLabel.ONE_FART -> 0
        ShelfLabel.INCLUDED, ShelfLabel.OWNED -> 1
        ShelfLabel.FREE -> 2
    }

/**
 * Keeps the order of one visit: everything stays in the group it was first seen in, so nothing jumps after a purchase.
 * [reset] starts the next visit.
 */
class ShelfOrder {
    private val ranks = mutableMapOf<String, Int>()

    fun reset() = ranks.clear()

    fun items(shelf: List<ShelfItem>): List<ShelfItem> = shelf.sortedBy { rankOf(it.item.id, it.label) }

    fun packs(shelf: List<ShelfPack>): List<ShelfPack> = shelf.sortedBy { rankOf(it.pack.id, it.label) }

    private fun rankOf(id: String, label: ShelfLabel) = ranks.getOrPut(id) { label.rank }
}
