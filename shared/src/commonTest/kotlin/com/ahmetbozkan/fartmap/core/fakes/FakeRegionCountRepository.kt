package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.map.RegionCountRepository
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountsUpdate
import com.ahmetbozkan.fartmap.core.domain.map.RegionQuery
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.transformWhile

/** Records each region subscription; [emit] feeds the latest. A [RegionCountsUpdate.Failed] ends the flow, as for real. */
class FakeRegionCountRepository : RegionCountRepository {
    val queries = mutableListOf<RegionQuery>()
    private var latest: MutableSharedFlow<RegionCountsUpdate>? = null

    override fun observeRegionCounts(query: RegionQuery): Flow<RegionCountsUpdate> {
        queries += query
        val flow = MutableSharedFlow<RegionCountsUpdate>(replay = 1)
        latest = flow
        return flow.transformWhile { update ->
            emit(update)
            update !is RegionCountsUpdate.Failed
        }
    }

    suspend fun emit(update: RegionCountsUpdate) {
        checkNotNull(latest) { "no region subscription yet" }.emit(update)
    }
}
