package com.ahmetbozkan.fartmap.core.domain.map

import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** Explore-map decision 13: the client sums the last 7 UTC days and shows any count of 1 or more. */
class RegionCountsTest {
    private val today = LocalDate(2026, 12, 12)

    @Test
    fun theLastSevenDaysAndTomorrowCountOlderDaysDoNot() {
        val days = mapOf(
            "2026-12-05" to 100, // 7 days ago: outside
            "2026-12-06" to 1, // 6 days ago: the first counted day
            "2026-12-10" to 2,
            "2026-12-12" to 3, // today
            "2026-12-13" to 4, // tomorrow (server clock ahead): counted
            "2026-12-14" to 50, // two days ahead: ignored
        )

        assertEquals(1 + 2 + 3 + 4, RegionCounts.lastWeekTotal(days, today))
    }

    @Test
    fun negativeAndMalformedDaysAddNothing() {
        assertEquals(
            2,
            RegionCounts.lastWeekTotal(mapOf("2026-12-11" to -5, "yesterday" to 9, "2026-12-12" to 2), today)
        )
        assertEquals(0, RegionCounts.lastWeekTotal(emptyMap(), today))
    }

    @Test
    fun theWindowCrossesAMonthAndAYear() {
        val newYear = LocalDate(2027, 1, 2)
        val days = mapOf("2026-12-26" to 7, "2026-12-27" to 1, "2027-01-01" to 2)

        assertEquals(3, RegionCounts.lastWeekTotal(days, newYear))
    }

    @Test
    fun onlyCellsWithAtLeastOneFartInTheWindowBecomeBubbles() {
        val counts = listOf(
            RegionCount("sxk9", 4, 41.0, 28.9, mapOf("2026-12-12" to 3)),
            RegionCount("sxk3", 4, 40.8, 29.1, mapOf("2026-11-01" to 40)),
            RegionCount("sxk1", 4, 40.7, 29.2, emptyMap()),
        )

        assertEquals(listOf(RegionBubble("sxk9", 4, 41.0, 28.9, 3)), RegionCounts.bubbles(counts, today))
    }

    @Test
    fun aQueryIsForLevelThreeOrFourOnly() {
        RegionQuery(3, MapArea.World)
        RegionQuery(4, MapArea.Cells(listOf("sxk")))
        assertFailsWith<IllegalArgumentException> { RegionQuery(5, MapArea.World) }
    }
}
