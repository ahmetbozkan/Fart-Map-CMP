package com.ahmetbozkan.fartmap.feature.feed

import com.ahmetbozkan.fartmap.core.domain.fart.FartFetch
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.location.Geohash
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeFeedRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.feed.domain.LoadFeed
import com.ahmetbozkan.fartmap.feature.feed.domain.NearbyArea
import com.ahmetbozkan.fartmap.feature.feed.domain.NearbyStart
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoadFeedTest {
    private val feed = FakeFeedRepository()
    private val farts = FakeMapFartRepository()
    private val load = LoadFeed(feed, farts)

    private val lat = 41.0082
    private val lng = 28.9784
    private val limit = 20

    private fun fart(id: String, reactions: Int = 0) = MapFart(
        id = id,
        authorUid = "bob",
        lat = lat,
        lng = lng,
        flavorLevel = 3,
        timestampEpochMs = 1_000,
        visibility = VisibilityMode.FOLLOWERS,
        reactionCount = reactions,
    )

    private fun page(vararg ids: String, next: OwnFartsCursor? = null) =
        AppResult.Success(OwnFartsPage(ids.map { fart(it) }, next))

    private fun start(result: AppResult<NearbyStart>) = (result as AppResult.Success).value

    @Test
    fun aFullFirstPageStaysOnTheThreeByThreeCells() = runTest {
        val cursor = OwnFartsCursor(1, "a")
        feed.nearbyResults[9 to null] = page("a", next = cursor)

        val started = start(load.nearbyStart(lat, lng, limit))

        assertEquals(Geohash.neighbourhood(Geohash.encode(lat, lng)), started.area.cells)
        assertFalse(started.area.widened)
        assertEquals(1, feed.nearbyRequests.size, "no wider read")
        assertTrue(started.page.items.all { it.countsKnown }, "Nearby rows read live docs")
    }

    @Test
    fun aThinAreaWidensOnceToTheFiveByFiveBlock() = runTest {
        feed.nearbyResults[9 to null] = page("a")
        feed.nearbyResults[21 to null] = page("a", "b")

        val started = start(load.nearbyStart(lat, lng, limit))

        assertTrue(started.area.widened)
        // Istanbul: a geohash-6 cell is about 0.61 km tall and 0.92 km wide; 2.5 cells of the shorter side.
        assertTrue(started.area.reachMeters in 1_450..1_600, "reach ${started.area.reachMeters}")
        assertEquals(Geohash.ring(Geohash.encode(lat, lng), radius = 2), started.area.cells)
        assertEquals(listOf("a", "b"), started.page.items.map { it.fart.id })
        assertEquals(listOf(9, 21), feed.nearbyRequests.map { it.cells.size })
    }

    @Test
    fun aFailedWiderReadKeepsTheNarrowPage() = runTest {
        feed.nearbyResults[9 to null] = page("a")
        feed.nearbyResults[21 to null] = AppResult.Failure(AppError.NetworkUnavailable)

        val started = start(load.nearbyStart(lat, lng, limit))

        assertFalse(started.area.widened)
        assertEquals(listOf("a"), started.page.items.map { it.fart.id })
    }

    @Test
    fun aFailedFirstReadFailsWithoutWidening() = runTest {
        feed.nearbyResults[9 to null] = AppResult.Failure(AppError.NetworkUnavailable)

        assertEquals(AppResult.Failure(AppError.NetworkUnavailable), load.nearbyStart(lat, lng, limit))
        assertEquals(1, feed.nearbyRequests.size)
    }

    @Test
    fun anInvalidCentreIsATypedFailure() = runTest {
        assertEquals(AppResult.Failure(AppError.ValidationFailed("centre")), load.nearbyStart(Double.NaN, lng, limit))
        assertTrue(feed.nearbyRequests.isEmpty())
    }

    @Test
    fun laterNearbyPagesKeepTheSettledArea() = runTest {
        val area = NearbyArea(Geohash.ring(Geohash.encode(lat, lng), radius = 2), widened = true, reachMeters = 1_500)
        val cursor = OwnFartsCursor(5, "e")

        load.nearbyNext(area, cursor, limit)

        assertEquals(FakeFeedRepository.NearbyRequest(area.cells, cursor, limit), feed.nearbyRequests.single())
    }

    @Test
    fun followingRowsTakeTheLiveFartsCounts() = runTest {
        feed.followingResults[null] = page("a")
        farts.fetchResults["a"] = FartFetch.Found(fart("a", reactions = 7), isHidden = false, isRemoved = false)

        val result = load.followingPage("me", after = null, limit = limit) as AppResult.Success

        assertEquals(7, result.value.items.single().fart.reactionCount)
    }

    @Test
    fun goneHiddenOrRemovedFollowingFartsAreDroppedButTheCursorStays() = runTest {
        val cursor = OwnFartsCursor(1, "d")
        feed.followingResults[null] = page("a", "b", "c", "d", next = cursor)
        farts.fetchResults["a"] = FartFetch.Found(fart("a"), isHidden = true, isRemoved = false)
        farts.fetchResults["b"] = FartFetch.Found(fart("b"), isHidden = false, isRemoved = true)
        // "c" is missing: deleted, or no longer readable.
        farts.fetchResults["d"] = FartFetch.Found(fart("d"), isHidden = false, isRemoved = false)

        val result = load.followingPage("me", after = null, limit = limit) as AppResult.Success

        assertEquals(listOf("d"), result.value.items.map { it.fart.id })
        assertEquals(cursor, result.value.next)
    }

    @Test
    fun anUnreadableLiveFartKeepsItsCopyWithCountsMarkedUnknown() = runTest {
        feed.followingResults[null] = page("a", "b")
        farts.fetchResults["a"] = FartFetch.Failed(AppError.NetworkUnavailable)
        farts.fetchResults["b"] = FartFetch.Found(fart("b", reactions = 2), isHidden = false, isRemoved = false)

        val result = load.followingPage("me", after = null, limit = limit) as AppResult.Success

        assertEquals(listOf("a" to false, "b" to true), result.value.items.map { it.fart.id to it.countsKnown })
    }

    @Test
    fun aPageLargerThanTheCeilingIsRefusedWithoutReading() = runTest {
        val tooMany = LoadFeed.MAX_PAGE + 1

        assertEquals(AppResult.Failure(AppError.ValidationFailed("limit")), load.followingPage("me", null, tooMany))
        assertEquals(AppResult.Failure(AppError.ValidationFailed("limit")), load.nearbyStart(lat, lng, tooMany))
        assertTrue(feed.followingRequests.isEmpty() && feed.nearbyRequests.isEmpty())
    }

    @Test
    fun aFailedFollowingPagePassesThrough() = runTest {
        feed.followingResults[null] = AppResult.Failure(AppError.PermissionDenied)

        assertEquals(AppResult.Failure(AppError.PermissionDenied), load.followingPage("me", null, limit))
        assertTrue(farts.fetchCalls.isEmpty())
    }
}
