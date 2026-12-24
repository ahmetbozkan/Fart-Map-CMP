package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * One rewarded ad for [itemId]. [uid] and [itemId] travel through the ad network to our reward callback, which issues
 * the token. [underAge] is everyone not known to be 18+: ads without personalization or tracking, and no consent form
 * (monetization-plumbing decision 5). It can't carry a location (ADR-0017).
 */
data class RewardedAdRequest(val uid: String, val itemId: String, val underAge: Boolean) {
    /** Never prints the uid. */
    override fun toString(): String = "RewardedAdRequest(itemId=$itemId, underAge=$underAge)"
}

/** How the ad ended. [EARNED] means watched, not unlocked: the token comes from the server. */
enum class RewardedAdResult { EARNED, DISMISSED, NO_AD, NOT_ALLOWED }

/** The ad SDK and its consent form (AdMob + UMP) behind domain-safe types. */
interface RewardedAdProvider {
    /** Whether this build has ads at all. Asking contacts nobody. */
    val isAvailable: Boolean

    /**
     * Asks for ad consent first where the law requires it, then loads and shows one ad. Nothing about ads runs before
     * the first call (decision 6). A second call while one is running is a `Conflict`.
     */
    suspend fun show(request: RewardedAdRequest): AppResult<RewardedAdResult>

    /** Whether Settings must offer "Ad privacy" (Google's rule where consent was asked). No before any [show]. */
    suspend fun needsPrivacyOptions(underAge: Boolean): Boolean

    /** The form that changes an earlier ad consent choice. Only after [needsPrivacyOptions] said yes. */
    suspend fun showPrivacyOptions(): AppResult<Unit>
}

/** A build without ads: iOS until monetization-plumbing chunk 6, and Android without an ad unit. */
class UnavailableRewardedAdProvider : RewardedAdProvider {
    override val isAvailable: Boolean = false

    override suspend fun show(request: RewardedAdRequest): AppResult<RewardedAdResult> =
        AppResult.Success(RewardedAdResult.NO_AD)

    override suspend fun needsPrivacyOptions(underAge: Boolean): Boolean = false

    override suspend fun showPrivacyOptions(): AppResult<Unit> = AppResult.Success(Unit)
}
