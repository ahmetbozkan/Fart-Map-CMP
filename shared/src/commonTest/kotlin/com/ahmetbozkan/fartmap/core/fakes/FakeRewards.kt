package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.RewardedAdRequest
import com.ahmetbozkan.fartmap.core.platform.RewardedAdResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/** The tokens as a hot flow the test sets; null models a list that hasn't loaded yet. */
class FakeRewardedUnlockRepository(unlocks: RewardedUnlocks? = RewardedUnlocks()) : RewardedUnlockRepository {
    val unlocks = MutableStateFlow(unlocks)

    /** What the server answers; by default the same list, or no answer at all while [unlocks] is null. */
    var current: AppResult<RewardedUnlocks>? = null

    override fun observeUnlocks(uid: String): Flow<RewardedUnlocks> = unlocks.filterNotNull()

    override suspend fun currentUnlocks(uid: String): AppResult<RewardedUnlocks> =
        current ?: AppResult.Success(unlocks.filterNotNull().first())
}

/** Answers every ad with [result]; [onShow] runs while the ad is up. */
class FakeRewardedAdProvider : RewardedAdProvider {
    val requests = mutableListOf<RewardedAdRequest>()
    var result: AppResult<RewardedAdResult> = AppResult.Success(RewardedAdResult.EARNED)
    var onShow: () -> Unit = {}

    override suspend fun show(request: RewardedAdRequest): AppResult<RewardedAdResult> {
        requests += request
        onShow()
        return result
    }

    override suspend fun needsPrivacyOptions(underAge: Boolean): Boolean = false

    override suspend fun showPrivacyOptions(): AppResult<Unit> = AppResult.Success(Unit)
}
