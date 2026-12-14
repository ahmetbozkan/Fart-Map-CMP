package com.ahmetbozkan.fartmap.core.domain.profile

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** my-profile decision 5: the kept streak shows while its last day is today or yesterday, else 0; best never drops. */
class UserStatsTest {
    private val today = LocalDate(2027, 1, 1)
    private fun stats(last: LocalDate?) = UserStats.ZERO.copy(currentStreak = 4, bestStreak = 9, lastStreakDay = last)

    @Test
    fun aStreakLoggedTodayOrYesterdayShows() {
        assertEquals(4, stats(today).displayStreak(today))
        assertEquals(4, stats(LocalDate(2026, 12, 31)).displayStreak(today))
    }

    @Test
    fun aMissedDayShowsZeroAndKeepsBest() {
        val lapsed = stats(LocalDate(2026, 12, 30))
        assertEquals(0, lapsed.displayStreak(today))
        assertEquals(9, lapsed.bestStreak)
    }

    @Test
    fun noStreakDayShowsZero() {
        assertEquals(0, stats(null).displayStreak(today))
    }
}
