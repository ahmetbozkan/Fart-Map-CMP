package com.ahmetbozkan.fartmap.core.domain.map

import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/**
 * One server-kept regional bucket, `region_counts/{cell}` (DataContracts §3.19, explore-map decision 13): the count of
 * PUBLIC, visible, non-official farts per UTC day in a geohash cell of [level] 3 or 4. [centerLat]/[centerLng] are the
 * cell's centre, where its bubble is drawn: a cell, never a person's point. [days] maps `YYYY-MM-DD` to a count.
 */
data class RegionCount(
    val cell: String,
    val level: Int,
    val centerLat: Double,
    val centerLng: Double,
    val days: Map<String, Int>,
)

/** Region cells of one [level] in [area]: [MapArea.Cells] prefixes no longer than [level], or the whole world. */
data class RegionQuery(val level: Int, val area: MapArea) {
    init {
        require(level == RegionCounts.FINE_LEVEL || level == RegionCounts.COARSE_LEVEL) { "level must be 3 or 4" }
    }
}

/** One result of a live region query. [Failed] ends the flow; the caller re-subscribes to retry. */
sealed interface RegionCountsUpdate {
    data class Loaded(
        val counts: List<RegionCount>,
        val isFromCache: Boolean,
        val isTruncated: Boolean = false,
    ) : RegionCountsUpdate

    data class Failed(val error: AppError) : RegionCountsUpdate
}

/** Live `region_counts` reads (Firestore in `firebaseData`; signed-in read, server-only write). Never throws. */
fun interface RegionCountRepository {
    fun observeRegionCounts(query: RegionQuery): Flow<RegionCountsUpdate>
}

/** The client's side of the regional counts: which days count, and the bubble a cell shows. */
object RegionCounts {
    /** Geohash-4 (≈ 40 km), shown just below city zoom. */
    const val FINE_LEVEL = 4

    /** Geohash-3 (≈ 150 km), shown further out. */
    const val COARSE_LEVEL = 3

    /** The map shows the farts of the last 7 UTC days, today included. */
    const val WINDOW_DAYS = 7

    /**
     * The sum of [days] over the [WINDOW_DAYS] UTC days ending [today], plus tomorrow: the server writes by its own
     * `created_at`, so a day ahead of a slow device clock still counts. Negative and unknown keys are ignored.
     */
    fun lastWeekTotal(days: Map<String, Int>, today: LocalDate): Int {
        val first = today.minus(WINDOW_DAYS - 1, DateTimeUnit.DAY)
        val window = (0..WINDOW_DAYS).map { first.plus(it, DateTimeUnit.DAY).toString() }.toSet()
        return days.entries.sumOf { (day, count) -> if (day in window) count.coerceAtLeast(0).toLong() else 0L }
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
    }

    /** A bubble for every cell with at least one fart in the window (decision 13: any count ≥ 1, no place name). */
    fun bubbles(counts: List<RegionCount>, today: LocalDate): List<RegionBubble> = counts.mapNotNull { region ->
        val total = lastWeekTotal(region.days, today)
        if (total < 1) null else RegionBubble(region.cell, region.level, region.centerLat, region.centerLng, total)
    }
}

/** A regional count bubble on the zoomed-out map; tapping it zooms into [cell]. */
data class RegionBubble(
    val cell: String,
    val level: Int,
    val lat: Double,
    val lng: Double,
    val count: Int,
) {
    /** Map item id, never colliding with a fart id (Firestore ids have no `:`). */
    val id: String get() = "$ID_PREFIX$cell"

    companion object {
        const val ID_PREFIX = "region:"
    }
}
