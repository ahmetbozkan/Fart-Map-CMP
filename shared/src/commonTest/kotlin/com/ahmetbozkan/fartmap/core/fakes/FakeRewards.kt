package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.RewardedAdRequest
import com.ahmetbozkan.fartmap.core.platform.RewardedAdResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/** The tokens as a hot flow the test sets; null models a list that hasn't loaded yet. */
class FakeRewardedUnlockRepository(unlocks: RewardedUnlocks? = RewardedUnlocks()) : RewardedUnlockRepository {
    val unlocks = MutableStateFlow(unlocks)

    /** What the server answers; by default the same list, or no answer at all while [unlocks] is null. */
    var current: AppResult<RewardedUnlocks>? = null

    override fun observeUnlocks(uid: String): Flow<RewardedUnlocks> = unlocks.filterNotNull()

    override suspend fun currentUnlocks(uid: String): AppResult<RewardedUnlocks> =
        current ?: AppResult.Success(unlocks.filterNotNull().first())
}

/** Plays [progress] for every "Watch ad"; [watched] records an item when its flow is collected. */
class FakeRewardedAds : RewardedAds {
    override var isAvailable: Boolean = true
    var progress: Flow<RewardProgress> =
        flowOf(RewardProgress.InAd, RewardProgress.Unlocking, RewardProgress.Unlocked)
    val watched = mutableListOf<CosmeticItem>()

    override fun watch(item: CosmeticItem): Flow<RewardProgress> = flow {
        watched += item
        emitAll(progress)
    }
}

/** Answers every ad with [result]; [onShow] runs while the ad is up. */
class FakeRewardedAdProvider : RewardedAdProvider {
    override var isAvailable: Boolean = true
    val requests = mutableListOf<RewardedAdRequest>()
    var result: AppResult<RewardedAdResult> = AppResult.Success(RewardedAdResult.EARNED)
    var onShow: () -> Unit = {}

    override suspend fun show(request: RewardedAdRequest): AppResult<RewardedAdResult> {
        requests += request
        onShow()
        return result
    }

    var needsPrivacy = false
    var privacyResult: AppResult<Unit> = AppResult.Success(Unit)
    var privacyForms = 0
    val privacyChecks = mutableListOf<Boolean>()

    override suspend fun needsPrivacyOptions(underAge: Boolean): Boolean {
        privacyChecks += underAge
        return needsPrivacy
    }

    override suspend fun showPrivacyOptions(): AppResult<Unit> {
        privacyForms++
        return privacyResult
    }
}
