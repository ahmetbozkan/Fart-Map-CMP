package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.feed.FeedRepository
import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * Nearby pages answer by cell count (9 = the 3 x 3 block, 21 = the rounded 5 x 5 one) and cursor; Following pages by cursor.
 * Anything not set is an empty last page. Every request is recorded.
 */
class FakeFeedRepository : FeedRepository {
    data class NearbyRequest(val cells: List<String>, val after: OwnFartsCursor?, val limit: Int)
    data class FollowingRequest(val uid: String, val after: OwnFartsCursor?, val limit: Int)

    val nearbyRequests = mutableListOf<NearbyRequest>()
    val followingRequests = mutableListOf<FollowingRequest>()
    val nearbyResults = mutableMapOf<Pair<Int, OwnFartsCursor?>, AppResult<OwnFartsPage>>()
    val followingResults = mutableMapOf<OwnFartsCursor?, AppResult<OwnFartsPage>>()

    override suspend fun nearbyPage(cells: List<String>, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage> {
        nearbyRequests += NearbyRequest(cells, after, limit)
        return nearbyResults[cells.size to after] ?: AppResult.Success(OwnFartsPage(emptyList(), next = null))
    }

    override suspend fun followingPage(uid: String, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage> {
        followingRequests += FollowingRequest(uid, after, limit)
        return followingResults[after] ?: AppResult.Success(OwnFartsPage(emptyList(), next = null))
    }
}
