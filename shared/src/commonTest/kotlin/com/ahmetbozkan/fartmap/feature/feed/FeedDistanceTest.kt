package com.ahmetbozkan.fartmap.feature.feed

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.feature.feed.domain.FeedDistance
import kotlin.test.Test
import kotlin.test.assertEquals

class FeedDistanceTest {
    @Test
    fun underTenKilometresRoundsToTheNearestHundredMetresAndNeverBelowAHundred() {
        assertEquals(100, FeedDistance.round(0.0))
        assertEquals(100, FeedDistance.round(149.0))
        assertEquals(800, FeedDistance.round(774.0))
        assertEquals(9_900, FeedDistance.round(9_870.0))
    }

    @Test
    fun fromTenKilometresRoundsToTheNearestKilometre() {
        assertEquals(10_000, FeedDistance.round(10_400.0))
        assertEquals(3_201_000, FeedDistance.round(3_200_600.0))
    }

    @Test
    fun measuresToTheFartsPublicPoint() {
        val fart = MapFart(
            id = "a",
            authorUid = "bob",
            lat = 41.0,
            lng = 29.0,
            flavorLevel = 3,
            timestampEpochMs = 0,
            visibility = VisibilityMode.PUBLIC,
        )

        // One degree of latitude is about 111.2 km.
        assertEquals(111_000, FeedDistance.roundedMeters(42.0, 29.0, fart))
    }
}
