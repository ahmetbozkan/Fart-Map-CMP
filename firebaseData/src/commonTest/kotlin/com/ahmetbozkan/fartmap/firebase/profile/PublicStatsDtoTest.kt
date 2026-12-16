package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.PublicStats
import com.ahmetbozkan.fartmap.core.domain.profile.PublicStatsUpdate
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** other-profiles decision 16: the public copy's fields map, defaults hold, odd values are safe. */
class PublicStatsDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun stats(raw: String) = json.decodeFromString(PublicStatsDto.serializer(), raw).toDomain()

    @Test
    fun everyFieldMapsAndBookkeepingIsIgnored() {
        val raw = """
            {"user_id": "u1", "fart_count": 12, "current_streak": 3, "best_streak": 9,
             "last_streak_day": "2026-12-16", "country_count": 4, "updated_at": {"seconds": 1}}
        """
        assertEquals(
            PublicStats(
                fartsLogged = 12,
                currentStreak = 3,
                bestStreak = 9,
                lastStreakDay = LocalDate(2026, 12, 16),
                countryCount = 4,
            ),
            stats(raw),
        )
    }

    @Test
    fun missingFieldsAreZeroAndAMalformedDayIsNoDay() {
        assertEquals(PublicStats.ZERO, stats("""{}"""))
        assertNull(stats("""{"last_streak_day": "16/12/2026"}""").lastStreakDay)
    }

    @Test
    fun negativeValuesShowAsZero() {
        val raw = """{"fart_count": -1, "current_streak": -2, "best_streak": -3, "country_count": -4}"""
        assertEquals(PublicStats.ZERO, stats(raw))
    }

    @Test
    fun aLapsedStreakShowsZeroButTodayAndYesterdayKeepIt() {
        val stats = PublicStats(currentStreak = 5, bestStreak = 7, lastStreakDay = LocalDate(2026, 12, 15))
        assertEquals(5, stats.displayStreak(LocalDate(2026, 12, 15)))
        assertEquals(5, stats.displayStreak(LocalDate(2026, 12, 16)))
        assertEquals(0, stats.displayStreak(LocalDate(2026, 12, 17)))
    }

    @Test
    fun aServerConfirmedMissIsZeroAndACacheOnlyMissIsNothing() {
        assertEquals(PublicStatsUpdate.Loaded(PublicStats.ZERO), publicStatsUpdateFor(false, false) { error("no doc") })
        assertNull(publicStatsUpdateFor(exists = false, fromCache = true) { error("no doc") })
        val doc = PublicStats(fartsLogged = 1)
        assertEquals(PublicStatsUpdate.Loaded(doc), publicStatsUpdateFor(exists = true, fromCache = true) { doc })
    }
}
