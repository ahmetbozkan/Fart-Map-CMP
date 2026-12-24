package com.ahmetbozkan.fartmap.core.domain.rewards

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.flow.Flow

/** The steps of one "Watch ad to try once" (ADR-0017). Everything but the first two ends the flow. */
sealed interface RewardProgress {
    /** Consent (first time, where required), loading, and the ad itself. */
    data object InAd : RewardProgress

    /** The ad was watched to the end; waiting for the server to issue the token. */
    data object Unlocking : RewardProgress

    /** The token is here: the item works on the next fart. */
    data object Unlocked : RewardProgress

    /** Watched, but the token hasn't arrived yet. It still unlocks the item when it does. */
    data object Delayed : RewardProgress

    /** No more ads for now; [nextAtMillis] is when the next one can earn a token, null when ads are switched off. */
    data class CapReached(val nextAtMillis: Long?) : RewardProgress

    /** Closed early: nothing is granted, and it isn't an error (ADR-0017). */
    data object Dismissed : RewardProgress

    /** No ad to show right now, or none in this build. */
    data object NoAd : RewardProgress

    /** The user's consent choice doesn't allow ads. */
    data object NotAllowed : RewardProgress

    data class Failed(val error: AppError) : RewardProgress
}

/** Opt-in rewarded ads, the only ad format in the app. Online only. The client never grants the unlock itself. */
interface RewardedAds {
    /** False in a build that can never show an ad; the option is hidden then. */
    val isAvailable: Boolean

    /** Cold: collecting it starts the flow for [item], cancelling it stops waiting. */
    fun watch(item: CosmeticItem): Flow<RewardProgress>
}
