package com.ahmetbozkan.fartmap.core.domain.location

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class GeohashNeighbourhoodTest {
    private val epsilon = 1e-9

    @Test
    fun anInteriorCellHasNineDistinctNeighboursOneStepApart() {
        val cell = Geohash.encode(41.0082, 28.9784)
        val home = Geohash.bounds(cell)

        val cells = Geohash.neighbourhood(cell)

        assertEquals(9, cells.size)
        assertEquals(9, cells.toSet().size)
        assertTrue(cell in cells)
        cells.forEach { neighbour ->
            assertEquals(cell.length, neighbour.length)
            val box = Geohash.bounds(neighbour)
            val latSteps = abs(home.centerLat - box.centerLat) / home.latSize
            val lngSteps = abs(home.centerLng - box.centerLng) / home.lngSize
            assertTrue(latSteps < epsilon || abs(latSteps - 1) < epsilon, "lat steps $latSteps")
            assertTrue(lngSteps < epsilon || abs(lngSteps - 1) < epsilon, "lng steps $lngSteps")
        }
    }

    @Test
    fun longitudeWrapsAtTheAntimeridian() {
        val cell = Geohash.encode(0.0, 179.999)

        val cells = Geohash.neighbourhood(cell)

        assertEquals(9, cells.size)
        assertTrue(cells.any { Geohash.bounds(it).centerLng < 0 }, "an east neighbour sits on the other side")
    }

    @Test
    fun theRowPastAPoleIsDropped() {
        val cells = Geohash.neighbourhood(Geohash.encode(89.999, 0.0))

        assertEquals(6, cells.size)
    }

    @Test
    fun aSingleCharacterCellWorks() {
        val cells = Geohash.neighbourhood("s")

        assertEquals(9, cells.size)
        assertTrue(cells.all { it.length == 1 })
    }

    @Test
    fun invalidCellsThrowLikeBounds() {
        assertFailsWith<IllegalArgumentException> { Geohash.neighbourhood("") }
        assertFailsWith<IllegalArgumentException> { Geohash.neighbourhood("a") }
    }
}
