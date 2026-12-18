package com.ahmetbozkan.fartmap.feature.feed.domain

import com.ahmetbozkan.fartmap.core.domain.fart.FartFetch
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.feed.FeedRepository
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * The cells a Nearby list reads; [widened] when the 3 × 3 block was too thin and the rounded 5 × 5 one (21 cells, see
 * [Geohash.ring]) is used.
 */
data class NearbyArea(val cells: List<String>, val widened: Boolean, val reachMeters: Int = 0)

/**
 * One feed row's fart. [countsKnown] is false for a Following row whose live fart couldn't be read (offline): its copy
 * carries no counters, so the row shows none rather than a false zero.
 */
data class FeedItem(val fart: MapFart, val countsKnown: Boolean = true)

/** One page of a feed list, newest first; [next] is null when this was the last page. */
data class FeedPage(val items: List<FeedItem>, val next: OwnFartsCursor?)

/**
 * The first Nearby page and the area every later page of that list keeps reading. A widened start replaces anything
 * shown so far: its first page was read from the wider area.
 */
data class NearbyStart(val area: NearbyArea, val page: FeedPage)

/**
 * The Feed's pages (feed decisions 6, 8, 10):
 * - Nearby starts on the 3 × 3 cells around the centre and widens once to the rounded 5 × 5 block when that whole area holds
 *   fewer than a page; later pages keep the area the first page settled on.
 * - Following pages carry live reaction counts: each copy is swapped for its live fart, read by id (the copies have no
 *   counters). A fart that is gone, unreadable, hidden or removed is dropped; one that can't be read right now (offline)
 *   keeps its copy, marked [FeedItem.countsKnown] false. The cursor still comes from the raw page, so a dropped fart never
 *   ends the list.
 * - [limit] is 1..[MAX_PAGE]: a Following page costs one read per row.
 */
class LoadFeed(
    private val feed: FeedRepository,
    private val farts: MapFartRepository,
) {
    suspend fun nearbyStart(lat: Double, lng: Double, limit: Int): AppResult<NearbyStart> {
        val centre = centreCell(lat, lng)
        return when {
            limit !in 1..MAX_PAGE -> AppResult.Failure(AppError.ValidationFailed("limit"))
            centre == null -> AppResult.Failure(AppError.ValidationFailed("centre"))
            else -> startAround(centre, limit)
        }
    }

    private suspend fun startAround(centre: String, limit: Int): AppResult<NearbyStart> {
        val narrow = NearbyArea(Geohash.neighbourhood(centre), widened = false, reachMeters = reach(centre, radius = 1))
        val first = when (val result = feed.nearbyPage(narrow.cells, after = null, limit = limit)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> result.value
        }
        val full = first.next != null || first.farts.size >= limit
        val start = if (full) NearbyStart(narrow, first.asFeedPage()) else widen(centre, narrow, first, limit)
        return AppResult.Success(start)
    }

    private suspend fun widen(centre: String, narrow: NearbyArea, first: OwnFartsPage, limit: Int): NearbyStart {
        val wide = NearbyArea(
            Geohash.ring(centre, radius = WIDE_RADIUS),
            widened = true,
            reachMeters = reach(centre, WIDE_RADIUS),
        )
        return when (val widened = feed.nearbyPage(wide.cells, after = null, limit = limit)) {
            is AppResult.Success -> NearbyStart(wide, widened.value.asFeedPage())
            // The wider read failed (logged by the repository): the narrow page is still a valid answer.
            is AppResult.Failure -> NearbyStart(narrow, first.asFeedPage())
        }
    }

    /**
     * How far the area reaches from its centre along its narrower axis, for the header's "within ~N km": [radius] cells
     * plus half the centre cell, on the cell's shorter side (longitude cells narrow towards the poles).
     */
    private fun reach(centre: String, radius: Int): Int {
        val box = Geohash.bounds(centre)
        val height = box.latSize * METERS_PER_DEGREE
        val width = box.lngSize * METERS_PER_DEGREE * cos(box.centerLat * PI / HALF_TURN_DEGREES)
        return ((radius + HALF) * minOf(height, width)).roundToInt()
    }

    /** The geohash-6 cell of the centre; null for coordinates outside the globe. */
    private fun centreCell(lat: Double, lng: Double): String? = try {
        Geohash.encode(lat, lng)
    } catch (
        @Suppress("SwallowedException") // an invalid centre becomes a typed failure; it holds nothing worth logging
        invalid: IllegalArgumentException,
    ) {
        null
    }

    suspend fun nearbyNext(area: NearbyArea, after: OwnFartsCursor, limit: Int): AppResult<FeedPage> {
        if (limit !in 1..MAX_PAGE) return AppResult.Failure(AppError.ValidationFailed("limit"))
        return when (val result = feed.nearbyPage(area.cells, after, limit)) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(result.value.asFeedPage())
        }
    }

    suspend fun followingPage(uid: String, after: OwnFartsCursor?, limit: Int): AppResult<FeedPage> {
        if (limit !in 1..MAX_PAGE) return AppResult.Failure(AppError.ValidationFailed("limit"))
        return when (val result = feed.followingPage(uid, after, limit)) {
            is AppResult.Failure -> result
            is AppResult.Success -> AppResult.Success(FeedPage(withLiveCounts(result.value.farts), result.value.next))
        }
    }

    private suspend fun withLiveCounts(copies: List<MapFart>): List<FeedItem> = coroutineScope {
        copies.map { copy -> async { live(copy, farts.fetchFart(copy.id)) } }.awaitAll().filterNotNull()
    }

    private fun live(copy: MapFart, fetch: FartFetch): FeedItem? = when (fetch) {
        is FartFetch.Found -> FeedItem(fetch.fart).takeUnless { fetch.isHidden || fetch.isRemoved }
        // Gone, or no longer readable (unfollowed, blocked: the read is denied and reads as missing).
        FartFetch.Missing -> null
        is FartFetch.Failed -> FeedItem(copy, countsKnown = false)
    }

    private fun OwnFartsPage.asFeedPage() = FeedPage(farts.map { FeedItem(it) }, next)

    companion object {
        /** The largest page the Feed asks for. */
        const val MAX_PAGE = 20

        /** The rounded 5 × 5 block: 21 cells, inside [FeedRepository.MAX_NEARBY_CELLS]. */
        private const val WIDE_RADIUS = 2
        private const val METERS_PER_DEGREE = 111_320.0
        private const val HALF_TURN_DEGREES = 180.0
        private const val HALF = 0.5
    }
}
