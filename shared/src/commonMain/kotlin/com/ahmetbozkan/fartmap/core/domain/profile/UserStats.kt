package com.ahmetbozkan.fartmap.core.domain.profile

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/**
 * The user's own activity counters, kept by the server in `user_stats/{uid}` (STORY-01-07-04, ADR-0027), with the daily
 * streak and countries marked (my-profile decisions 3–7, 17–18). Never computed on the client. Values are never
 * negative here (the server may lag for a moment).
 */
data class UserStats(
    val fartsLogged: Int,
    val reactionsReceived: Int,
    val daysActive: Int,
    /** The streak as of [lastStreakDay]; the server only updates it on a log, so read it through [displayStreak]. */
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    /** The user's local day of the last log that counted for the streak; null before the first. */
    val lastStreakDay: LocalDate? = null,
    /** ISO 3166-1 alpha-2 codes, in the order the server added them. */
    val countries: List<String> = emptyList(),
    val countryCount: Int = 0,
) {
    val isEmpty: Boolean get() = fartsLogged == 0 && reactionsReceived == 0 && daysActive == 0

    /**
     * The streak to show on [today] (the user's local date): the kept streak while its last day is today or yesterday,
     * otherwise 0, because the day after it was missed. The best streak is never affected (decision 5).
     */
    fun displayStreak(today: LocalDate): Int = streakShownOn(today, currentStreak, lastStreakDay)

    companion object {
        val ZERO = UserStats(fartsLogged = 0, reactionsReceived = 0, daysActive = 0)
    }
}

/**
 * The streak to show on [today]: [currentStreak] while [lastStreakDay] is today or yesterday, otherwise 0 (the day
 * after it was missed). Shared by the owner's stats and the public copy others see.
 */
internal fun streakShownOn(today: LocalDate, currentStreak: Int, lastStreakDay: LocalDate?): Int {
    val last = lastStreakDay ?: return 0
    return if (last >= today.minus(DatePeriod(days = 1))) currentStreak else 0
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
