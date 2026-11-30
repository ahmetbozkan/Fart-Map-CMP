package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.runtime.Composable
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_age_days
import com.ahmetbozkan.fartmap.resources.map_age_hours
import com.ahmetbozkan.fartmap.resources.map_age_just_now
import com.ahmetbozkan.fartmap.resources.map_age_minutes
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How long ago a fart happened, in the largest whole unit. A future time (clock skew) reads as just now. */
data class FartAge(val unit: AgeUnit, val count: Int)

enum class AgeUnit { JUST_NOW, MINUTES, HOURS, DAYS }

private const val MINUTE_MS = 60_000L
private const val HOUR_MS = 60 * MINUTE_MS
private const val DAY_MS = 24 * HOUR_MS

fun fartAge(nowEpochMs: Long, thenEpochMs: Long): FartAge {
    val elapsed = nowEpochMs - thenEpochMs
    return when {
        elapsed < MINUTE_MS -> FartAge(AgeUnit.JUST_NOW, 0)
        elapsed < HOUR_MS -> FartAge(AgeUnit.MINUTES, (elapsed / MINUTE_MS).toInt())
        elapsed < DAY_MS -> FartAge(AgeUnit.HOURS, (elapsed / HOUR_MS).toInt())
        else -> FartAge(AgeUnit.DAYS, (elapsed / DAY_MS).coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    }
}

/** The age as words ("just now", "2 hours ago"), shared by the marker label and the detail sheet. */
@Composable
fun FartAge.agoText(): String = when (unit) {
    AgeUnit.JUST_NOW -> stringResource(Res.string.map_age_just_now)
    AgeUnit.MINUTES -> pluralStringResource(Res.plurals.map_age_minutes, count, count)
    AgeUnit.HOURS -> pluralStringResource(Res.plurals.map_age_hours, count, count)
    AgeUnit.DAYS -> pluralStringResource(Res.plurals.map_age_days, count, count)
}
