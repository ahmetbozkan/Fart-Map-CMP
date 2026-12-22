package com.ahmetbozkan.fartmap.core.domain.rewards

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * One rewarded-ad token (DataContracts.md §3.15): it pays for [itemId] on exactly one fart. [isUsable] is false once a
 * fart used it, also a fart that is still waiting to sync, and shortly before it expires.
 */
data class UnlockToken(
    val id: String,
    val itemId: String,
    val expiresAtMillis: Long,
    val isUsable: Boolean,
)

/**
 * The caller's tokens of the last 24 hours, used or not. A token lives exactly as long as it counts toward the rolling
 * cap (monetization-plumbing decisions 3 and 4), so this list is also what the cap counts.
 */
data class RewardedUnlocks(val tokens: List<UnlockToken> = emptyList()) {
    /** The usable token for [itemId] that expires first. */
    fun usableFor(itemId: String): UnlockToken? =
        tokens.filter { it.isUsable && it.itemId == itemId }.minByOrNull { it.expiresAtMillis }

    /** When the next ad can earn a token again; null while there is room under [cap]. Display only: the server decides. */
    fun nextSlotAtMillis(cap: Int): Long? = when {
        cap <= 0 -> Long.MAX_VALUE
        tokens.size < cap -> null
        else -> tokens.map { it.expiresAtMillis }.sorted()[tokens.size - cap]
    }
}

/**
 * The token each item needs, keyed by item id: only active paid items that aren't in [owned]. A fart must not name a token for
 * an item the user may use anyway, since the token would be used up (DataContracts.md §3.2.1).
 */
fun tokensByItem(
    unlocks: RewardedUnlocks,
    catalog: List<CosmeticItem>,
    owned: Set<String>,
): Map<String, UnlockToken> = catalog
    .filter { it.isActive && !it.isFree && it.id !in owned }
    .mapNotNull { item -> unlocks.usableFor(item.id)?.let { item.id to it } }
    .toMap()

/** The caller's tokens (implemented in `firebaseData`). Reads only: the ad network's callback issues them. */
interface RewardedUnlockRepository {
    /**
     * Updates on every change, also when a token expires. A read failure is logged and retried; nothing is emitted
     * meanwhile.
     */
    fun observeUnlocks(uid: String): Flow<RewardedUnlocks>

    /** The server's list, never the local cache's: a stale one could show an ad that can't earn anything. */
    suspend fun currentUnlocks(uid: String): AppResult<RewardedUnlocks>
}
