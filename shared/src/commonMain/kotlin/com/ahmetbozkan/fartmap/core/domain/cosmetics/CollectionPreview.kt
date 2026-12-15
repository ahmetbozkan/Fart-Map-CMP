package com.ahmetbozkan.fartmap.core.domain.cosmetics

/** One tile of the Profile Collection card (my-profile screen decision 15). */
data class CollectionTileItem(val id: String, val name: String, val worn: Boolean, val locked: Boolean)

/**
 * The Collection card: [ownedCount] usable avatars (free or owned) of [totalCount] on offer, [remaining] still locked,
 * and up to four [tiles]: the worn avatar first, then other usable ones, then at least one locked paid avatar whenever
 * one exists (the card's reason to tap). UX only: the server decides what the user owns.
 */
data class CollectionPreview(
    val ownedCount: Int,
    val totalCount: Int,
    val remaining: Int,
    val tiles: List<CollectionTileItem>,
)

private const val DEFAULT_SLOTS = 4

fun collectionPreview(
    catalog: List<CosmeticItem>,
    owned: Set<String>,
    worn: String?,
    slots: Int = DEFAULT_SLOTS,
): CollectionPreview {
    val avatars = catalog.filter { it.type == CosmeticType.AVATAR }.sortedWith(catalogOrder)
        .ifEmpty { StarterCosmetics.items.filter { it.type == CosmeticType.AVATAR } }
    val withStatus = avatars.mapNotNull { item -> cosmeticStatus(item, owned)?.let { item to it } }
    val usable = withStatus.filter { it.second != CosmeticStatus.LOCKED }.map { it.first }
        .sortedByDescending { it.id == worn }
    val locked = withStatus.filter { it.second == CosmeticStatus.LOCKED }.map { it.first }
    val usableSlots = if (locked.isEmpty()) slots else (slots - 1).coerceAtMost(usable.size)
    val shown = usable.take(usableSlots) + locked.take(slots - usable.take(usableSlots).size)
    return CollectionPreview(
        ownedCount = usable.size,
        totalCount = withStatus.size,
        remaining = locked.size,
        tiles = shown.map { item ->
            CollectionTileItem(
                id = item.id,
                name = item.name,
                worn = item.id == worn,
                locked = item in locked,
            )
        },
    )
}
