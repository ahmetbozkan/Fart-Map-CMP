package com.ahmetbozkan.fartmap.feature.logfart.presentation

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// The "When" chips (log-sheet decision 5): the past 24 h only, never the future (journey decision 12). Pure, so the
// ViewModel and the tests agree on every boundary.

/** How far back a log may go; the bound is client-side only (an offline-queued log can reach the server late). */
val LOG_TIME_WINDOW = 24.hours

/** "This morning" is 08:00 today; it shows from 09:00, before that "Last night" (23:00 yesterday) does. */
private const val MORNING_HOUR = 8
private const val MORNING_SHOWN_FROM_HOUR = 9
private const val NIGHT_HOUR = 23

/** The third chip at [nowMs] in [zone]: [WhenChip.MORNING] or [WhenChip.LAST_NIGHT], never both. */
@OptIn(ExperimentalTime::class)
fun dayPartChip(nowMs: Long, zone: TimeZone): WhenChip =
    if (Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(zone).hour >= MORNING_SHOWN_FROM_HOUR) {
        WhenChip.MORNING
    } else {
        WhenChip.LAST_NIGHT
    }

/** The time a preset chip stands for, relative to [nowMs] (the sheet's open time). [WhenChip.PICKED] is [nowMs]. */
@OptIn(ExperimentalTime::class)
fun chipTime(chip: WhenChip, nowMs: Long, zone: TimeZone): Long {
    val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(zone).date
    fun at(date: LocalDate, hour: Int): Long =
        clampToWindow(LocalDateTime(date, LocalTime(hour, 0)).toInstant(zone).toEpochMilliseconds(), nowMs)
    return when (chip) {
        WhenChip.JUST_NOW, WhenChip.PICKED -> nowMs
        WhenChip.HOUR_AGO -> nowMs - 1.hours.inWholeMilliseconds
        WhenChip.MORNING -> at(today, MORNING_HOUR)
        WhenChip.LAST_NIGHT -> at(today.minus(DatePeriod(days = 1)), NIGHT_HOUR)
    }
}

/**
 * "Pick…": the most recent [hour]:[minute] that isn't in the future, so a time later than now means yesterday. A
 * DST gap moves it forward (kotlinx-datetime); the result always lands within [LOG_TIME_WINDOW].
 */
@OptIn(ExperimentalTime::class)
fun pastOccurrence(hour: Int, minute: Int, nowMs: Long, zone: TimeZone): Long {
    val today = Instant.fromEpochMilliseconds(nowMs).toLocalDateTime(zone).date
    val todayAt = LocalDateTime(today, LocalTime(hour, minute)).toInstant(zone).toEpochMilliseconds()
    val candidate = if (todayAt <= nowMs) {
        todayAt
    } else {
        LocalDateTime(today.minus(DatePeriod(days = 1)), LocalTime(hour, minute)).toInstant(zone).toEpochMilliseconds()
    }
    return clampToWindow(candidate, nowMs)
}

/** Inside [nowMs] − [LOG_TIME_WINDOW] .. [nowMs]. */
fun clampToWindow(epochMs: Long, nowMs: Long): Long =
    epochMs.coerceIn(nowMs - LOG_TIME_WINDOW.inWholeMilliseconds, nowMs)

/** The picked time's hour and minute in [zone], for the chip label and the picker's start. */
@OptIn(ExperimentalTime::class)
fun localTimeOf(epochMs: Long, zone: TimeZone): LocalTime =
    Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(zone).time

/** "14:05" in [zone] (ISO hours and minutes: digits only, so it needs no translation). */
fun clockText(epochMs: Long, zone: TimeZone): String {
    val time = localTimeOf(epochMs, zone)
    return LocalTime(time.hour, time.minute).toString()
}
