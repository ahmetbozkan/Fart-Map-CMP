package com.ahmetbozkan.fartmap.core.domain.profile

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * What anyone signed in sees of someone's activity (other-profiles decisions 1 and 16): the server's public copy of
 * their `user_stats` in `public_stats/{uid}`, every fart counted. The country list and reactions stay owner-only.
 * Values are never negative here.
 */
data class PublicStats(
    val fartsLogged: Int = 0,
    /** The streak as of [lastStreakDay]; read it through [displayStreak]. */
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastStreakDay: LocalDate? = null,
    val countryCount: Int = 0,
) {
    /** The streak to show on [today] (the viewer's local date), like the owner's own (my-profile decision 5). */
    fun displayStreak(today: LocalDate): Int = streakShownOn(today, currentStreak, lastStreakDay)

    companion object {
        val ZERO = PublicStats()
    }
}

/** One step of the public-stats listener. */
sealed interface PublicStatsUpdate {
    data class Loaded(val stats: PublicStats) : PublicStatsUpdate

    /** The listener failed and ended; subscribe again to retry. */
    data object Failed : PublicStatsUpdate
}

/** Read-only access to `public_stats/{uid}` (implemented in `firebaseData`; readable by anyone signed in). */
fun interface PublicStatsRepository {
    /**
     * [uid]'s public numbers, live and cache first. A doc the server confirms missing is [PublicStats.ZERO]; a miss
     * served only from the local cache emits nothing. A listener failure emits [PublicStatsUpdate.Failed] and ends.
     */
    fun observePublicStats(uid: String): Flow<PublicStatsUpdate>
}
