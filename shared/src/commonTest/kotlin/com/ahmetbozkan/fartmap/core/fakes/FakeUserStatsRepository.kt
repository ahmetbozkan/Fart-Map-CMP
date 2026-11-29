package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Each subscription gets its own stream; [emit] feeds the latest one. A [UserStatsUpdate.Failed] ends that stream,
 * like the real listener. [subscriptions] records the uid of every subscribe.
 */
class FakeUserStatsRepository : UserStatsRepository {
    val subscriptions = mutableListOf<String>()
    private var current: Channel<UserStatsUpdate>? = null

    override fun observeOwnStats(uid: String): Flow<UserStatsUpdate> = flow {
        subscriptions += uid
        val channel = Channel<UserStatsUpdate>(Channel.UNLIMITED)
        current = channel
        for (update in channel) {
            emit(update)
            if (update == UserStatsUpdate.Failed) break
        }
    }

    fun emit(update: UserStatsUpdate) {
        checkNotNull(current) { "nobody is subscribed" }.trySend(update)
    }
}
