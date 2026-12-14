package com.ahmetbozkan.fartmap.core.domain.location

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The 500 m leash (ADR-0032 decision 3). */
class MapLeashTest {
    private val leash = MapLeash(41.05, 29.02)

    @Test
    fun aPointInsideIsKept() {
        assertEquals(DeviceLocation(41.051, 29.021), leash.clamp(41.051, 29.021))
    }

    @Test
    fun aPointOutsideLandsOnTheEdgeInTheSameDirection() {
        val clamped = leash.clamp(41.10, 29.02)

        val meters = Distance.meters(leash.centerLat, leash.centerLng, clamped.lat, clamped.lng)
        assertTrue(meters in 495.0..501.0, "$meters m")
        assertTrue(clamped.lat > leash.centerLat)
        assertEquals(leash.centerLng, clamped.lng, 1e-9)
    }

    @Test
    fun theBoundsHoldTheWholeCircle() {
        val bounds = leash.bounds
        listOf(0.0 to 1.0, 0.0 to -1.0, 1.0 to 0.0, -1.0 to 0.0).forEach { (north, east) ->
            val edge = leash.clamp(leash.centerLat + north, leash.centerLng + east)
            assertTrue(edge.lat in bounds.south..bounds.north && edge.lng in bounds.west..bounds.east)
        }
    }
}
