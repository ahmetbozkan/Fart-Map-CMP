package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsUpdate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile

/**
 * Per-uid public stats: an absent key emits nothing yet (a listener with no snapshot). Setting [PublicStatsUpdate.Failed]
 * for a uid ends that uid's stream, like the real listener. [subscriptions] records every subscribe.
 */
class FakePublicStatsRepository : PublicStatsRepository {
    val stats = MutableStateFlow<Map<String, PublicStatsUpdate>>(emptyMap())
    val subscriptions = mutableListOf<String>()

    override fun observePublicStats(uid: String): Flow<PublicStatsUpdate> {
        subscriptions += uid
        return stats.filter { uid in it }.map { it.getValue(uid) }.transformWhile { update ->
            emit(update)
            update != PublicStatsUpdate.Failed
        }
    }
}
