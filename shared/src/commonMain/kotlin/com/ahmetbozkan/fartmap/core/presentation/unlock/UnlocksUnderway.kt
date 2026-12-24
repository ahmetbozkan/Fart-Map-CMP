package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes

/**
 * The purchases and ads that are still on their way, for the life of the app: they run in [scope], not in the sheet, so
 * closing it stops nothing, and a reopened sheet picks them up instead of offering to pay or watch again. It grants
 * nothing; the sheet still waits for the server. Main thread only.
 *
 * After the app restarts this is empty. The store itself then refuses to sell the same product twice.
 */
class UnlocksUnderway(
    private val store: CosmeticStore,
    private val ads: RewardedAds,
    private val unlocks: RewardedUnlockRepository,
    private val scope: CoroutineScope,
) {
    private data class Key(val uid: String, val id: String)

    private class Purchase(val target: PurchaseTarget, val progress: StateFlow<PurchaseProgress>)

    private val purchases = mutableMapOf<Key, Purchase>()
    private val watched = mutableMapOf<Key, StateFlow<RewardProgress>>()

    /** Starts the purchase, or returns the one already on its way. */
    fun buy(uid: String, target: PurchaseTarget): StateFlow<PurchaseProgress> {
        val key = Key(uid, target.productId)
        purchases[key]?.let { return it.progress }
        val progress = MutableStateFlow<PurchaseProgress>(PurchaseProgress.InStore)
        purchases[key] = Purchase(target, progress)
        scope.launch {
            store.buy(target).collect {
                if (!it.isUnderway()) purchases.remove(key)
                progress.value = it
            }
        }
        return progress
    }

    /** A purchase on its way that will unlock [targetId], also as part of a pack. */
    fun purchaseOf(uid: String, targetId: String): StateFlow<PurchaseProgress>? {
        val own = purchases[Key(uid, targetId)]
        val run = own ?: purchases.entries.firstOrNull { (key, purchase) ->
            key.uid == uid && targetId in (purchase.target as? PurchaseTarget.Pack)?.itemIds.orEmpty()
        }?.value
        return run?.progress
    }

    /** Starts the ad, or returns the one already on its way for [item]. */
    fun watch(uid: String, item: CosmeticItem): StateFlow<RewardProgress> {
        val key = Key(uid, item.id)
        watched[key]?.let { return it }
        val progress = MutableStateFlow<RewardProgress>(RewardProgress.InAd)
        watched[key] = progress
        scope.launch {
            ads.watch(item).collect {
                if (!it.isUnderway()) watched.remove(key)
                progress.value = it
            }
            // A late reward is remembered until it lands, but not forever: the token can also be used up elsewhere.
            if (progress.value == RewardProgress.Delayed) {
                withTimeoutOrNull(LATE_REWARD_KEPT) {
                    unlocks.observeUnlocks(uid).first { it.usableFor(item.id) != null }
                }
                watched.remove(key)
            }
        }
        return progress
    }

    fun adFor(uid: String, itemId: String): StateFlow<RewardProgress>? = watched[Key(uid, itemId)]

    private fun PurchaseProgress.isUnderway(): Boolean = when (this) {
        PurchaseProgress.InStore, PurchaseProgress.Unlocking, PurchaseProgress.Restoring -> true
        PurchaseProgress.Delayed, PurchaseProgress.PaymentPending -> true
        PurchaseProgress.Unlocked, PurchaseProgress.AlreadyOwned, PurchaseProgress.Cancelled -> false
        is PurchaseProgress.Failed -> false
    }

    private fun RewardProgress.isUnderway(): Boolean =
        this == RewardProgress.InAd || this == RewardProgress.Unlocking || this == RewardProgress.Delayed

    internal companion object {
        val LATE_REWARD_KEPT = 10.minutes
    }
}
