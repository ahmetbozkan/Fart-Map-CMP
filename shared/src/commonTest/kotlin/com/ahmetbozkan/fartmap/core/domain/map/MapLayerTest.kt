package com.ahmetbozkan.fartmap.core.domain.map

import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import kotlin.test.Test
import kotlin.test.assertEquals

/** `screens/map.md` "Zoom levels": farts zoomed in, geohash-4 then geohash-3 counts further out; My never switches. */
class MapLayerTest {
    @Test
    fun globalSwitchesFromFartsToFineThenCoarseRegionsAsItZoomsOut() {
        assertEquals(MapLayer.FARTS, MapLayer.forZoom(MapCamera.CITY_ZOOM, MapFilter.EVERYONE))
        assertEquals(MapLayer.FARTS, MapLayer.forZoom(MapLayer.FARTS_MIN_ZOOM, MapFilter.EVERYONE))
        assertEquals(MapLayer.FINE_REGIONS, MapLayer.forZoom(9.9f, MapFilter.EVERYONE))
        assertEquals(MapLayer.FINE_REGIONS, MapLayer.forZoom(MapLayer.FINE_REGIONS_MIN_ZOOM, MapFilter.EVERYONE))
        assertEquals(MapLayer.COARSE_REGIONS, MapLayer.forZoom(7.9f, MapFilter.EVERYONE))
        assertEquals(MapLayer.COARSE_REGIONS, MapLayer.forZoom(MapCamera.MIN_ZOOM, MapFilter.EVERYONE))
    }

    @Test
    fun myFartsStayFartsAtEveryZoom() {
        listOf(MapCamera.MIN_ZOOM, 5f, 9f, MapCamera.CITY_ZOOM).forEach { zoom ->
            assertEquals(MapLayer.FARTS, MapLayer.forZoom(zoom, MapFilter.MINE))
        }
    }

    @Test
    fun regionLayersReadGeohashFourThenThree() {
        assertEquals(4, MapLayer.FINE_REGIONS.regionLevel)
        assertEquals(3, MapLayer.COARSE_REGIONS.regionLevel)
        assertEquals(null, MapLayer.FARTS.regionLevel)
    }

    @Test
    fun aRegionTapLandsOneLayerFurtherIn() {
        assertEquals(MapLayer.FINE_REGIONS, MapLayer.forZoom(MapLayer.zoomInto(3), MapFilter.EVERYONE))
        assertEquals(MapLayer.FARTS, MapLayer.forZoom(MapLayer.zoomInto(4), MapFilter.EVERYONE))
    }

    @Test
    fun theLaunchCityIsTheFirstCameraAtCityZoom() {
        assertEquals(MapCamera.CITY_ZOOM, MapCamera.DEFAULT.zoom)
    }
}
