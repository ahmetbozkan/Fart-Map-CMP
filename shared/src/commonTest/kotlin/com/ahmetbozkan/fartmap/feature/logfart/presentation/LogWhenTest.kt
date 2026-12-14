package com.ahmetbozkan.fartmap.feature.logfart.presentation

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/** The "When" chips (log-sheet decision 5): within the last 24 h, never in the future. */
@OptIn(ExperimentalTime::class)
class LogWhenTest {
    private val zone = TimeZone.UTC

    private fun at(hour: Int, minute: Int = 0, day: Int = 14): Long =
        LocalDateTime(2026, 12, day, hour, minute).toInstant(zone).toEpochMilliseconds()

    @Test
    fun theThirdChipIsThisMorningFromNineAndLastNightBefore() {
        assertEquals(WhenChip.MORNING, dayPartChip(at(9), zone))
        assertEquals(WhenChip.MORNING, dayPartChip(at(22), zone))
        assertEquals(WhenChip.LAST_NIGHT, dayPartChip(at(8, 59), zone))
        assertEquals(WhenChip.LAST_NIGHT, dayPartChip(at(0, 30), zone))
    }

    @Test
    fun presetChipsMapToTheirTimes() {
        val now = at(14, 30)

        assertEquals(now, chipTime(WhenChip.JUST_NOW, now, zone))
        assertEquals(at(13, 30), chipTime(WhenChip.HOUR_AGO, now, zone))
        assertEquals(at(8), chipTime(WhenChip.MORNING, now, zone))
        assertEquals(at(23, day = 13), chipTime(WhenChip.LAST_NIGHT, at(2), zone))
    }

    @Test
    fun aPickedTimeLaterThanNowMeansYesterday() {
        val now = at(10)

        assertEquals(at(9, 15), pastOccurrence(9, 15, now, zone))
        assertEquals(at(22, day = 13), pastOccurrence(22, 0, now, zone))
        assertEquals(now, pastOccurrence(10, 0, now, zone), "now itself is not the future")
    }

    @Test
    fun everyChipStaysInsideTheWindow() {
        val now = at(0, 5)
        WhenChip.entries.forEach { chip ->
            val time = chipTime(chip, now, zone)
            assertTrue(time <= now && time >= now - LOG_TIME_WINDOW.inWholeMilliseconds, "$chip")
        }
        (0..23).forEach { hour ->
            val time = pastOccurrence(hour, 59, now, zone)
            assertTrue(time <= now && time >= now - LOG_TIME_WINDOW.inWholeMilliseconds, "$hour:59")
        }
    }

    @Test
    fun thePickedChipShowsHoursAndMinutes() {
        assertEquals("09:05", clockText(at(9, 5), zone))
        assertEquals("23:00", clockText(at(23), zone))
    }
}
