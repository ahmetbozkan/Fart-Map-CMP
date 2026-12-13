package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.fart.FartFetch
import com.ahmetbozkan.fartmap.core.domain.fart.FartPoint
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.MapQuery
import com.ahmetbozkan.fartmap.core.domain.fart.NearbyQuery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.transformWhile

/**
 * Records each subscription; a test pushes results into the latest one with [emit]. Like the real repository, a
 * [MapFartsUpdate.Failed] ends the flow.
 */
class FakeMapFartRepository : MapFartRepository {
    val queries = mutableListOf<MapQuery>()
    private var latest: MutableSharedFlow<MapFartsUpdate>? = null

    override fun observeMapFarts(query: MapQuery): Flow<MapFartsUpdate> {
        queries += query
        val flow = MutableSharedFlow<MapFartsUpdate>(replay = 1)
        latest = flow
        return flow.transformWhile { update ->
            emit(update)
            update !is MapFartsUpdate.Failed
        }
    }

    suspend fun emit(update: MapFartsUpdate) {
        checkNotNull(latest) { "no subscription yet" }.emit(update)
    }

    val nearbyQueries = mutableListOf<NearbyQuery>()
    private var latestNearby: MutableSharedFlow<MapFartsUpdate>? = null

    override fun observeNearbyFarts(query: NearbyQuery): Flow<MapFartsUpdate> {
        nearbyQueries += query
        val flow = MutableSharedFlow<MapFartsUpdate>(replay = 1)
        latestNearby = flow
        return flow.transformWhile { update ->
            emit(update)
            update !is MapFartsUpdate.Failed
        }
    }

    suspend fun emitNearby(update: MapFartsUpdate) {
        checkNotNull(latestNearby) { "no nearby subscription yet" }.emit(update)
    }

    /** What [fetchFart] answers per id; an id not in the map is [FartFetch.Missing]. */
    val fetchResults = mutableMapOf<String, FartFetch>()

    /** When set, [fetchFart] suspends until it completes (a slow or hanging read). */
    var fetchGate: CompletableDeferred<Unit>? = null
    val fetchCalls = mutableListOf<String>()

    override suspend fun fetchFart(fartId: String): FartFetch {
        fetchCalls += fartId
        fetchGate?.await()
        return fetchResults[fartId] ?: FartFetch.Missing
    }

    /** What [ownFartPoint] answers per id; an id not in the map has no point. */
    val ownPoints = mutableMapOf<String, FartPoint>()
    val ownPointCalls = mutableListOf<String>()

    /** When set, [ownFartPoint] suspends until it completes (a slow read). */
    var ownPointGate: CompletableDeferred<Unit>? = null

    override suspend fun ownFartPoint(fartId: String): FartPoint? {
        ownPointCalls += fartId
        ownPointGate?.await()
        return ownPoints[fartId]
    }
}
