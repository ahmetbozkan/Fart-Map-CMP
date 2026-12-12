package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Distance
import com.ahmetbozkan.fartmap.core.domain.map.MapLayer
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.presentation.fart.DistanceBucket
import com.ahmetbozkan.fartmap.core.presentation.fart.distanceFrom
import com.ahmetbozkan.fartmap.core.presentation.fart.topReaction
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `screens/nearby-carousel.md`: what the carousel holds, when it shows, and how a card reads distance and reactions. */
class NearbyCarouselTest {
    private fun fart(id: String, at: Long) = MapFart(id, "other", 41.0, 29.0, 3, at, VisibilityMode.PUBLIC)

    private val ready = MapState(status = MapDataStatus.Ready(false))

    @Test
    fun theCarouselHoldsTheNewestTwentyFartsInView() {
        val farts = (1..25).map { fart("f$it", at = it * 1_000L) }

        val carousel = ready.copy(farts = farts.shuffled()).carousel

        assertEquals(MapState.CAROUSEL_SIZE, carousel.size)
        assertEquals((25 downTo 6).map { "f$it" }, carousel.map { it.id })
    }

    @Test
    fun aRegionLayerHasNoCarousel() {
        val state = ready.copy(layer = MapLayer.FINE_REGIONS, farts = listOf(fart("a", 1)))

        assertTrue(state.carousel.isEmpty())
        assertFalse(state.showCarousel)
    }

    @Test
    fun anOpenSheetANoticeOrAnErrorHidesTheCarousel() {
        val withCards = ready.copy(farts = listOf(fart("a", 1)))
        assertTrue(withCards.showCarousel)

        assertFalse(withCards.copy(selectedMarkerId = "a").showCarousel)
        assertFalse(withCards.copy(locationNotice = LocationNotice.BLOCKED).showCarousel)
        assertFalse(withCards.copy(openNotice = OpenNotice.UNAVAILABLE).showCarousel)
        assertFalse(withCards.copy(status = MapDataStatus.Failed(AppError.NetworkUnavailable)).showCarousel)
        assertFalse(withCards.copy(status = MapDataStatus.Loading).showCarousel)
        assertFalse(ready.showCarousel)
    }

    @Test
    fun distanceIsCoarseUnderAKilometreAndWholeKilometresAbove() {
        assertEquals(DistanceBucket.UnderOneKm, DistanceBucket.of(0.0))
        assertEquals(DistanceBucket.UnderOneKm, DistanceBucket.of(999.0))
        assertEquals(DistanceBucket.Km(1), DistanceBucket.of(1_000.0))
        assertEquals(DistanceBucket.Km(3), DistanceBucket.of(2_600.0))
        assertEquals(DistanceBucket.Km(12), DistanceBucket.of(12_400.0))
    }

    @Test
    fun distanceNeedsTheUsersOwnLocation() {
        val fart = fart("a", 1)

        assertNull(fart.distanceFrom(null))
        assertEquals(DistanceBucket.Km(11), fart.distanceFrom(DeviceLocation(41.1, 29.0)))
    }

    @Test
    fun haversineMatchesAKnownDistance() {
        // One degree of latitude is about 111.2 km.
        val meters = Distance.meters(41.0, 29.0, 42.0, 29.0)

        assertTrue(abs(meters - 111_195.0) < 100.0, "was $meters")
    }

    @Test
    fun theTopReactionIsTheMostUsedWithTiesToTheEarlierType() {
        assertNull(emptyMap<ReactionType, Int>().topReaction())
        assertNull(mapOf(ReactionType.RIP to 0).topReaction())
        assertEquals(ReactionType.LEGEND, mapOf(ReactionType.DEAD to 2, ReactionType.LEGEND to 5).topReaction())
        assertEquals(ReactionType.TOXIC, mapOf(ReactionType.LEGEND to 3, ReactionType.TOXIC to 3).topReaction())
    }
}
