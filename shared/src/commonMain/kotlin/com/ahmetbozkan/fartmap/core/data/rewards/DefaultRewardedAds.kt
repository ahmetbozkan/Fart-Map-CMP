package com.ahmetbozkan.fartmap.core.data.rewards

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.RewardedAdRequest
import com.ahmetbozkan.fartmap.core.platform.RewardedAdResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

/**
 * [RewardedAds] over the ad SDK. Before an ad it checks what the user already has, so nobody watches one for nothing: an
 * item they may use anyway, or a usable token, ends as [RewardProgress.Unlocked] at once, a full cap as
 * [RewardProgress.CapReached]. After the ad only a new server-issued token ends the wait.
 */
@Suppress("LongParameterList") // constructor injection; every dependency is one contract
class DefaultRewardedAds(
    private val sessions: SessionRepository,
    private val ads: RewardedAdProvider,
    private val unlocks: RewardedUnlockRepository,
    private val cosmetics: CosmeticRepository,
    private val config: RemoteConfig,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
) : RewardedAds {

    override val isAvailable: Boolean get() = ads.isAvailable

    override fun watch(item: CosmeticItem): Flow<RewardProgress> = flow {
        val user = sessions.session.value as? SessionState.Active
        when {
            user == null -> emit(RewardProgress.Failed(AppError.AuthExpired))
            !item.isActive || !item.rewardedUnlockable ->
                emit(RewardProgress.Failed(AppError.ValidationFailed("rewarded_unlockable")))
            !network.isOnline() -> emit(RewardProgress.Failed(AppError.NetworkUnavailable))
            else -> {
                val early = endsBeforeTheAd(user.uid, item)
                if (early != null) emit(early) else showAd(user, item)
            }
        }
    }

    /** Null when an ad can earn something. Never decided from a stale cache, so an unreadable list ends the flow. */
    private suspend fun endsBeforeTheAd(uid: String, item: CosmeticItem): RewardProgress? {
        val current = withTimeoutOrNull(READ_TIMEOUT) {
            if (item.isFree || item.id in cosmetics.observeOwnedItemIds(uid).first()) {
                AppResult.Success(null)
            } else {
                unlocks.currentUnlocks(uid)
            }
        }
        return when (current) {
            null -> RewardProgress.Failed(AppError.Timeout)
            is AppResult.Failure -> RewardProgress.Failed(current.error)
            is AppResult.Success -> endsWith(current.value, item)
        }
    }

    /** [unlocks] is null for an item that needs no token at all. */
    private fun endsWith(unlocks: RewardedUnlocks?, item: CosmeticItem): RewardProgress? = when {
        unlocks == null || unlocks.usableFor(item.id) != null -> RewardProgress.Unlocked
        else -> unlocks.nextSlotAtMillis(config.get(RemoteConfigKeys.RewardedAdDailyCap).toInt())
            ?.let { capReached(item, it) }
    }

    private fun capReached(item: CosmeticItem, nextAt: Long): RewardProgress {
        analytics.track(AnalyticsEvent.RewardedAdFailed(item.type, "cap_reached"))
        return RewardProgress.CapReached(nextAt.takeIf { it != Long.MAX_VALUE })
    }

    private suspend fun FlowCollector<RewardProgress>.showAd(user: SessionState.Active, item: CosmeticItem) {
        analytics.track(AnalyticsEvent.RewardedAdRequested(item.type))
        emit(RewardProgress.InAd)
        // Unknown counts as under age: personalized ads need a known adult.
        val request = RewardedAdRequest(user.uid, item.id, underAge = user.ageBand != AgeBand.ADULT)
        when (val result = ads.show(request)) {
            is AppResult.Failure -> ended(item, result.error.category, RewardProgress.Failed(result.error))
            is AppResult.Success -> when (result.value) {
                RewardedAdResult.EARNED -> {
                    analytics.track(AnalyticsEvent.RewardedAdCompleted(item.type))
                    emit(RewardProgress.Unlocking)
                    emit(awaitToken(user.uid, item.id))
                }
                RewardedAdResult.DISMISSED -> ended(item, "dismissed", RewardProgress.Dismissed)
                RewardedAdResult.NO_AD -> ended(item, "no_ad", RewardProgress.NoAd)
                RewardedAdResult.NOT_ALLOWED -> ended(item, "not_allowed", RewardProgress.NotAllowed)
            }
        }
    }

    private suspend fun FlowCollector<RewardProgress>.ended(item: CosmeticItem, category: String, end: RewardProgress) {
        analytics.track(AnalyticsEvent.RewardedAdFailed(item.type, category))
        emit(end)
    }

    /** There was no usable token for the item before the ad, so any usable one now is the reward. */
    private suspend fun awaitToken(uid: String, itemId: String): RewardProgress {
        val token = withTimeoutOrNull(TOKEN_TIMEOUT) {
            unlocks.observeUnlocks(uid).first { it.usableFor(itemId) != null }
        }
        if (token != null) return RewardProgress.Unlocked
        logger.error(
            feature = "rewarded_ads",
            operation = "await_token",
            event = "reward_token_late",
            error = AppError.Timeout,
        )
        return RewardProgress.Delayed
    }

    internal companion object {
        val READ_TIMEOUT = 5.seconds

        /** Google's callback usually lands within seconds; it retries for a while when our function is slow. */
        val TOKEN_TIMEOUT = 20.seconds
    }
}
