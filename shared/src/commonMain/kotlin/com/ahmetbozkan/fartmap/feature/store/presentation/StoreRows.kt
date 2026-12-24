package com.ahmetbozkan.fartmap.feature.store.presentation

import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfPack

/** One row of the Store's scroll. A flat list, so the row of an item is known before anything is laid out. */
sealed interface StoreRow {
    val key: String

    data object Offline : StoreRow {
        override val key = "offline"
    }

    /** The all-access offer, or "All-access is on". */
    data class AllAccess(val isOn: Boolean) : StoreRow {
        override val key = "all_access"
    }

    data class Header(val section: StoreSection) : StoreRow {
        override val key = "header:${section.name}"
    }

    /** Null [packs]: still loading. */
    data class Packs(val packs: List<ShelfPack>?) : StoreRow {
        override val key = "packs"
    }

    data class Avatars(val items: List<ShelfItem>) : StoreRow {
        override val key = "avatars:${items.first().item.id}"
    }

    data class Sound(val item: ShelfItem) : StoreRow {
        override val key = "sound:${item.item.id}"
    }
}

enum class StoreSection { PACKS, AVATARS, SOUNDS }

const val AVATARS_PER_ROW = 3

/** The page top to bottom (decision 1). [offersAllAccess] is false until there is a paywall to open (chunk 5). */
fun StoreState.rows(offersAllAccess: Boolean): List<StoreRow> = buildList {
    if (isOffline) add(StoreRow.Offline)
    if (hasAllAccess || offersAllAccess) add(StoreRow.AllAccess(isOn = hasAllAccess))
    if (packs == null || packs.isNotEmpty()) {
        add(StoreRow.Header(StoreSection.PACKS))
        add(StoreRow.Packs(packs))
    }
    add(StoreRow.Header(StoreSection.AVATARS))
    avatars.chunked(AVATARS_PER_ROW).forEach { add(StoreRow.Avatars(it)) }
    add(StoreRow.Header(StoreSection.SOUNDS))
    sounds.forEach { add(StoreRow.Sound(it)) }
}

/** The row showing [itemId], null when the Store doesn't list it. */
fun List<StoreRow>.indexOfItem(itemId: String): Int? = indexOfFirst { row ->
    when (row) {
        is StoreRow.Avatars -> row.items.any { it.item.id == itemId }
        is StoreRow.Sound -> row.item.item.id == itemId
        else -> false
    }
}.takeIf { it >= 0 }
