package com.ahmetbozkan.fartmap.core.domain.map

/**
 * What the map draws at a zoom (`screens/map.md` "Zoom levels"): the loaded farts (clustered) from [FARTS_MIN_ZOOM]
 * in, regional count bubbles below it: geohash-4 cells first, geohash-3 below [FINE_REGIONS_MIN_ZOOM]. Under
 * [MapFilter.MINE] the map always shows the user's own farts: region counts cover everyone's public farts.
 */
enum class MapLayer(val regionLevel: Int?) {
    FARTS(null),
    FINE_REGIONS(RegionCounts.FINE_LEVEL),
    COARSE_REGIONS(RegionCounts.COARSE_LEVEL);

    companion object {
        /** Just under city zoom ([com.ahmetbozkan.fartmap.core.domain.location.MapCamera.CITY_ZOOM]): farts start here. */
        const val FARTS_MIN_ZOOM = 10f

        /** Geohash-4 cells (≈ 40 km) from here up to [FARTS_MIN_ZOOM]; geohash-3 (≈ 150 km) below. */
        const val FINE_REGIONS_MIN_ZOOM = 8f

        fun forZoom(zoom: Float, filter: MapFilter): MapLayer = when {
            filter != MapFilter.EVERYONE || zoom >= FARTS_MIN_ZOOM -> FARTS
            zoom >= FINE_REGIONS_MIN_ZOOM -> FINE_REGIONS
            else -> COARSE_REGIONS
        }

        /** The zoom a tap on a region bubble of [level] flies to: one step into the next layer, the cell filling the view. */
        fun zoomInto(level: Int): Float =
            if (level == RegionCounts.COARSE_LEVEL) FINE_REGIONS_MIN_ZOOM + 1 else FARTS_MIN_ZOOM + 1
    }
}
