package com.ahmetbozkan.fartmap.feature.wardrobe.domain

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.catalogOrder
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.packStatus

/** One Wardrobe row: an avatar or sound with its status (never hidden: hidden items aren't listed). */
data class WardrobeEntry(val item: CosmeticItem, val status: CosmeticStatus)

/** One pack row; [itemNames] are the pack's items the catalog knows, in pack order. */
data class WardrobePackEntry(val pack: CosmeticPack, val itemNames: List<String>, val status: CosmeticStatus)

/**
 * The rows of one section, with the same status rule as the pickers ([cosmeticStatus]), in [catalogOrder]. When no
 * row is usable (no catalog yet, offline first run), the bundled starter items come first as FREE so the section is
 * never empty; locked rows stay listed after them.
 */
fun wardrobeEntries(catalog: List<CosmeticItem>, owned: Set<String>, type: CosmeticType): List<WardrobeEntry> {
    val entries = catalog.asSequence()
        .filter { it.type == type }
        .sortedWith(catalogOrder)
        .mapNotNull { item -> cosmeticStatus(item, owned)?.let { WardrobeEntry(item, it) } }
        .toList()
    if (entries.any { it.status != CosmeticStatus.LOCKED }) return entries
    val starters = StarterCosmetics.items.filter { it.type == type }.map { WardrobeEntry(it, CosmeticStatus.FREE) }
    val starterIds = starters.map { it.item.id }.toSet()
    return starters + entries.filterNot { it.item.id in starterIds }
}

/** Active packs in sort order then id, each with [packStatus]. Retired packs are left out. */
fun wardrobePacks(packs: List<CosmeticPack>, catalog: List<CosmeticItem>, owned: Set<String>): List<WardrobePackEntry> {
    val names = catalog.associate { it.id to it.name }
    return packs.asSequence()
        .filter { it.isActive }
        .sortedWith(compareBy<CosmeticPack> { it.sortOrder }.thenBy { it.id })
        .map { pack -> WardrobePackEntry(pack, pack.itemIds.mapNotNull { names[it] }, packStatus(pack, owned)) }
        .toList()
}
