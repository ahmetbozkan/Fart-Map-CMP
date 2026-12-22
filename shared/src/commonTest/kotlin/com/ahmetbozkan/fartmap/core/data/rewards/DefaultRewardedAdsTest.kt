package com.ahmetbozkan.fartmap.core.data.rewards

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedAdProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.DefaultsRemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RewardedAdRequest
import com.ahmetbozkan.fartmap.core.platform.RewardedAdResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DefaultRewardedAdsTest {
    private val ads = FakeRewardedAdProvider()
    private val unlocks = FakeRewardedUnlockRepository()
    private val cosmetics = FakeCosmeticRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val king = CosmeticItem(
        id = "king",
        type = CosmeticType.AVATAR,
        name = "King",
        isFree = false,
        isActive = true,
        sortOrder = 1,
        rewardedUnlockable = true,
    )

    private fun rewards(ageBand: AgeBand = AgeBand.ADULT) = DefaultRewardedAds(
        sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.ANONYMOUS, ageBand)),
        ads = ads,
        unlocks = unlocks,
        cosmetics = cosmetics,
        config = DefaultsRemoteConfig(),
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(emptyList()),
    )

    private fun token(id: String, item: String, usable: Boolean = true) = UnlockToken(id, item, 1_000, usable)

    private fun trackedNames() = tracked.map { it.name to it.params["result_category"] }

    @Test
    fun aWatchedAdUnlocksOnlyOnceTheServerIssuedTheToken() = runTest {
        ads.onShow = { unlocks.unlocks.value = RewardedUnlocks(listOf(token("t", "king"))) }

        assertEquals(
            listOf(RewardProgress.InAd, RewardProgress.Unlocking, RewardProgress.Unlocked),
            rewards().watch(king).toList(),
        )
        assertEquals(listOf(RewardedAdRequest("u1", "king", underAge = false)), ads.requests)
        assertEquals(listOf("rewarded_ad_requested" to null, "rewarded_ad_completed" to null), trackedNames())
    }

    @Test
    fun withoutATokenTheWaitEndsAsDelayedNeverAsUnlocked() = runTest {
        ads.onShow = { unlocks.unlocks.value = RewardedUnlocks(listOf(token("t", "tuba"))) }

        assertEquals(RewardProgress.Delayed, rewards().watch(king).toList().last())
    }

    @Test
    fun onlyAKnownAdultGetsAnAdultAdRequest() = runTest {
        rewards(AgeBand.TEEN).watch(king).toList()
        rewards(AgeBand.UNKNOWN).watch(king).toList()

        assertTrue(ads.requests.size == 2 && ads.requests.all { it.underAge })
        assertFalse("u1" in ads.requests.first().toString())
    }

    @Test
    fun aUsableTokenOrAFullCapNeedsNoAd() = runTest {
        unlocks.unlocks.value = RewardedUnlocks(listOf(token("t", "king")))
        assertEquals(listOf<RewardProgress>(RewardProgress.Unlocked), rewards().watch(king).toList())

        unlocks.unlocks.value = RewardedUnlocks(List(3) { token("t$it", "king", usable = false) })
        assertEquals(listOf<RewardProgress>(RewardProgress.CapReached(1_000)), rewards().watch(king).toList())

        assertTrue(ads.requests.isEmpty())
        assertEquals(listOf<Pair<String, Any?>>("rewarded_ad_failed" to "cap_reached"), trackedNames())
    }

    @Test
    fun theServerListDecidesBeforeAnAdNotAStaleCache() = runTest {
        unlocks.unlocks.value = RewardedUnlocks()
        unlocks.current = AppResult.Success(RewardedUnlocks(listOf(token("t", "king"))))
        assertEquals(listOf<RewardProgress>(RewardProgress.Unlocked), rewards().watch(king).toList())

        unlocks.current = AppResult.Failure(AppError.PermissionDenied)
        assertEquals(RewardProgress.Failed(AppError.PermissionDenied), rewards().watch(king).toList().single())
        assertTrue(ads.requests.isEmpty())
    }

    @Test
    fun anItemTheUserAlreadyOwnsNeedsNoAd() = runTest {
        cosmetics.owned.value = setOf("king")

        assertEquals(listOf<RewardProgress>(RewardProgress.Unlocked), rewards().watch(king).toList())
        assertTrue(ads.requests.isEmpty())
    }

    @Test
    fun anAdThatEndsWithoutARewardGrantsNothing() = runTest {
        val ends = mapOf(
            AppResult.Success(RewardedAdResult.DISMISSED) to RewardProgress.Dismissed,
            AppResult.Success(RewardedAdResult.NO_AD) to RewardProgress.NoAd,
            AppResult.Success(RewardedAdResult.NOT_ALLOWED) to RewardProgress.NotAllowed,
            AppResult.Failure(AppError.Timeout) to RewardProgress.Failed(AppError.Timeout),
        )
        ends.forEach { (result, end) ->
            ads.result = result
            assertEquals(listOf(RewardProgress.InAd, end), rewards().watch(king).toList())
        }
        assertEquals(
            listOf<Any?>("dismissed", "no_ad", "not_allowed", "timeout"),
            tracked.filterIsInstance<AnalyticsEvent.RewardedAdFailed>().map { it.resultCategory },
        )
    }

    @Test
    fun offlineUnreadableOrNotOfferedItemsNeverShowAnAd() = runTest {
        val notOffered = king.copy(rewardedUnlockable = false)
        assertTrue(rewards().watch(notOffered).toList().single() is RewardProgress.Failed)

        unlocks.unlocks.value = null
        assertEquals(RewardProgress.Failed(AppError.Timeout), rewards().watch(king).toList().single())

        network.online = false
        assertEquals(RewardProgress.Failed(AppError.NetworkUnavailable), rewards().watch(king).toList().single())
        assertTrue(ads.requests.isEmpty())
    }
}
