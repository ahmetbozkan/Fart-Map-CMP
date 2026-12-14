package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/** STORY-01-07-04 acceptance 8. */
class UserStatsDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun stats(raw: String) = json.decodeFromString(UserStatsDto.serializer(), raw).toDomain()

    @Test
    fun everyCounterMapsAndServerBookkeepingIsIgnored() {
        val raw = """
            {"user_id": "u1", "fart_count": 12, "reactions_received_count": 34, "days_active_count": 5,
             "last_active_day": "2026-11-29", "updated_at": {"seconds": 1}}
        """
        assertEquals(UserStats(fartsLogged = 12, reactionsReceived = 34, daysActive = 5), stats(raw))
    }

    @Test
    fun streakAndCountriesMap() {
        val raw = """
            {"fart_count": 3, "current_streak": 2, "best_streak": 5, "last_streak_day": "2026-12-14",
             "countries": ["FR", "DE"], "country_count": 2}
        """
        val stats = stats(raw)
        assertEquals(2, stats.currentStreak)
        assertEquals(5, stats.bestStreak)
        assertEquals(LocalDate(2026, 12, 14), stats.lastStreakDay)
        assertEquals(listOf("FR", "DE"), stats.countries)
        assertEquals(2, stats.countryCount)
    }

    @Test
    fun aDocFromBeforeStreaksHasNoneAndAMalformedDayIsIgnored() {
        val old = stats("""{"fart_count": 1}""")
        assertEquals(0, old.currentStreak)
        assertNull(old.lastStreakDay)
        assertEquals(emptyList(), old.countries)
        val odd = stats("""{"last_streak_day": "14/12/2026", "countries": ["FR", "France", "FR"]}""")
        assertNull(odd.lastStreakDay)
        assertEquals(listOf("FR"), odd.countries)
    }

    @Test
    fun missingCountersAreZero() {
        assertEquals(UserStats.ZERO, stats("""{"user_id": "u1"}"""))
        assertEquals(UserStats(fartsLogged = 1, reactionsReceived = 0, daysActive = 0), stats("""{"fart_count": 1}"""))
    }

    @Test
    fun negativeCountersShowAsZero() {
        val raw = """{"fart_count": -1, "reactions_received_count": -2, "days_active_count": 3}"""
        assertEquals(UserStats(fartsLogged = 0, reactionsReceived = 0, daysActive = 3), stats(raw))
    }

    @Test
    fun aServerConfirmedMissingDocIsZeroAndACacheOnlyMissEmitsNothing() {
        val never = { fail("a missing doc is never decoded") }
        assertEquals(UserStatsUpdate.Loaded(UserStats.ZERO), statsUpdateFor(exists = false, fromCache = false, never))
        assertNull(statsUpdateFor(exists = false, fromCache = true, never))
        val some = UserStats(fartsLogged = 2, reactionsReceived = 1, daysActive = 1)
        assertEquals(UserStatsUpdate.Loaded(some), statsUpdateFor(exists = true, fromCache = true) { some })
    }
}
