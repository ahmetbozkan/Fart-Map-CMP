package com.ahmetbozkan.fartmap.feature.store.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfPack

/**
 * The Store (`20-store/screens/store.md`). [isLoading] until the catalog and the owned set have both arrived.
 * [packs] is null until they arrive. [prices] maps product ids to the store's own text: null while loading, and an id
 * without a price (or everything, with no answer from the store) shows a lock.
 */
data class StoreState(
    val isLoading: Boolean = true,
    val isOffline: Boolean = false,
    val hasAllAccess: Boolean = false,
    /** This build may sell all-access (paywall.md decision 5). */
    val offersAllAccess: Boolean = false,
    val packs: List<ShelfPack>? = null,
    val avatars: List<ShelfItem> = emptyList(),
    val sounds: List<ShelfItem> = emptyList(),
    val prices: Map<String, String>? = null,
)

/** What a locked item shows where its price goes. */
sealed interface PriceTag {
    data object Loading : PriceTag

    data class Price(val text: String) : PriceTag

    data object Lock : PriceTag
}

/** Offline nothing can be bought, so there are no prices either (decision 12). */
fun StoreState.priceTag(productId: String): PriceTag = when {
    isOffline -> PriceTag.Lock
    prices == null -> PriceTag.Loading
    else -> prices[productId]?.let(PriceTag::Price) ?: PriceTag.Lock
}

sealed interface StoreAction {
    /** The tab is showing. */
    data object Opened : StoreAction

    /** The tab is gone, or the screen is being rebuilt (a rotation): an [Opened] right after continues the visit. */
    data object Closed : StoreAction

    /** The open tab is on screen; it isn't while the app is in the background, which doesn't end the visit. */
    data object Shown : StoreAction
    data object Hidden : StoreAction

    data class Tapped(val target: UnlockTarget) : StoreAction

    /** ▶ on a sound row. */
    data class Hear(val soundId: String) : StoreAction

    /** "In the Store ›" on a fart, "See in Store" on a profile (decision 6). */
    data class OpenAt(val itemId: String) : StoreAction
}

sealed interface StoreEvent {
    /** Opens [target]'s sheet, over its place in the list when [scrollTo]. */
    data class OpenSheet(val target: UnlockTarget, val scrollTo: Boolean = false) : StoreEvent

    data class PlaySound(val soundId: String) : StoreEvent
}
