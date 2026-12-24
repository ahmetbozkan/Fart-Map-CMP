package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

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

    /** [settled] ends once the server has had its time to bring the purchases, or right after a failure. */
    class Restore(val result: Deferred<AppResult<Unit>>, val settled: Job)

    private val purchases = mutableMapOf<Key, Purchase>()
    private val restores = mutableMapOf<String, Restore>()
    private val watched = mutableMapOf<Key, StateFlow<RewardProgress>>()

    /** Starts the purchase, or returns the one already on its way. */
    fun buy(uid: String, target: PurchaseTarget): StateFlow<PurchaseProgress> {
        val key = Key(uid, target.productId)
        // The two all-access plans are one subscription: never start the second while the first is on its way.
        val running = purchases[key]?.progress ?: if (target is PurchaseTarget.AllAccess) subscriptionOf(uid) else null
        if (running != null) return running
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

    /** A purchase on its way that will unlock [targetId], also as part of a pack or through all-access. */
    fun purchaseOf(uid: String, targetId: String): StateFlow<PurchaseProgress>? {
        val own = purchases[Key(uid, targetId)]
        val run = own ?: purchases.entries.firstOrNull { (key, purchase) ->
            key.uid == uid && targetId in (purchase.target as? PurchaseTarget.Pack)?.itemIds.orEmpty()
        }?.value
        return run?.progress ?: paidSubscriptionOf(uid)
    }

    /**
     * All-access on its way that will cover any item, so none may be sold meanwhile. Not while its payment is pending:
     * that can take days or never happen, and must not close the whole shop.
     */
    fun paidSubscriptionOf(uid: String): StateFlow<PurchaseProgress>? =
        subscriptionOf(uid)?.takeIf { it.value != PurchaseProgress.PaymentPending }

    /** All-access on its way, whichever plan. */
    fun subscriptionOf(uid: String): StateFlow<PurchaseProgress>? = purchases.entries
        .firstOrNull { (key, purchase) -> key.uid == uid && purchase.target is PurchaseTarget.AllAccess }
        ?.value?.progress

    /** Starts a restore, or returns the one already running. [onResult] runs even when the screen has closed. */
    fun restore(uid: String, onResult: (AppResult<Unit>) -> Unit): Restore {
        restores[uid]?.let { return it }
        val result = scope.async { store.restore().also(onResult) }
        val settled = scope.launch(start = CoroutineStart.LAZY) {
            if (result.await() is AppResult.Success) delay(RESTORE_WAIT)
            restores.remove(uid)
        }
        return Restore(result, settled).also {
            restores[uid] = it
            settled.start()
        }
    }

    fun restoreOf(uid: String): Restore? = restores[uid]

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

        /** Same patience as after a purchase; the webhook usually lands within seconds. */
        val RESTORE_WAIT = 20.seconds
    }
}
