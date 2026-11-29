package com.ahmetbozkan.fartmap.core.domain.profile

import kotlinx.coroutines.flow.Flow

/**
 * The user's own activity counters, kept by the server in `user_stats/{uid}` (STORY-01-07-04, Proposed ADR-0027).
 * Never computed on the client. Values are never negative here (the server may lag for a moment).
 */
data class UserStats(
    val fartsLogged: Int,
    val reactionsReceived: Int,
    val daysActive: Int,
) {
    val isEmpty: Boolean get() = fartsLogged == 0 && reactionsReceived == 0 && daysActive == 0

    companion object {
        val ZERO = UserStats(fartsLogged = 0, reactionsReceived = 0, daysActive = 0)
    }
}

/** One step of the stats listener. */
sealed interface UserStatsUpdate {
    data class Loaded(val stats: UserStats) : UserStatsUpdate

    /** The listener failed and ended; subscribe again to retry. */
    data object Failed : UserStatsUpdate
}

/** Read-only access to `user_stats/{uid}` (implemented in `firebaseData`; only the owner may read it). */
fun interface UserStatsRepository {
    /**
     * [uid]'s counters, live and cache first. A doc the server confirms missing is [UserStats.ZERO]; a miss served
     * only from the local cache emits nothing (so a cold cache offline never shows false zeros). A listener failure
     * emits [UserStatsUpdate.Failed] and ends the flow.
     */
    fun observeOwnStats(uid: String): Flow<UserStatsUpdate>
}
