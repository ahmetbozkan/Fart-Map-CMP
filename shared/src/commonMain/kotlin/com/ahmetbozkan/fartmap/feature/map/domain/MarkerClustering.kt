package com.ahmetbozkan.fartmap.feature.map.domain

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

/** A group of farts drawn as one number bubble (`ClusterMarker`); [south]..[east] bound its members. */
data class FartCluster(
    val id: String,
    val lat: Double,
    val lng: Double,
    val count: Int,
    val south: Double,
    val west: Double,
    val north: Double,
    val east: Double,
)

/** What the map draws for a list of farts: [singles] as fart markers, [clusters] as number bubbles. */
data class Clustered(val singles: List<MapFart>, val clusters: List<FartCluster>) {
    companion object {
        val EMPTY = Clustered(emptyList(), emptyList())
    }
}

/**
 * On-device clustering in one shared pass (explore-map decision 4), so both native maps draw the same thing. A grid
 * in Web Mercator screen points at the camera's whole zoom level: farts sharing a [CELL_POINTS] square become one
 * cluster at their mean point. Whole zoom levels keep clusters stable while a pinch is in between. From
 * [MAX_CLUSTER_ZOOM] in, nothing clusters (farts at one fuzzed point would otherwise never split).
 */
object MarkerClustering {
    /** About a marker and a half: markers closer than this would overlap. */
    const val CELL_POINTS = 64.0
    const val MAX_CLUSTER_ZOOM = 17
    const val ID_PREFIX = "cluster:"
    private const val TILE_POINTS = 256.0
    private const val MAX_MERCATOR_LAT = 85.05112878
    private const val FIT_SHARE = 0.6
    private const val FALLBACK_STEP = 2f
    private const val FULL_TURN = 360.0

    /** [keepApart] farts (the open one, official landmarks) are never folded into a cluster. Output order is stable. */
    fun cluster(farts: List<MapFart>, zoom: Float, keepApart: (MapFart) -> Boolean = { false }): Clustered {
        val level = floor(zoom).toInt()
        if (level >= MAX_CLUSTER_ZOOM) return Clustered(farts.sortedBy { it.id }, emptyList())
        val world = TILE_POINTS * 2.0.pow(level)
        val (apart, groupable) = farts.partition(keepApart)
        val singles = apart.toMutableList()
        val clusters = mutableListOf<FartCluster>()
        groupable.groupBy { cellOf(it, world) }.forEach { (cell, members) ->
            if (members.size == 1) singles += members.single() else clusters += members.toCluster("$ID_PREFIX$level:$cell")
        }
        return Clustered(singles.sortedBy { it.id }, clusters.sortedBy { it.id })
    }

    /**
     * Where a tap on [cluster] flies: its centre, zoomed so its members fill about [FIT_SHARE] of [viewport], at least
     * one level in and at most [MAX_CLUSTER_ZOOM] (where it splits). Without a viewport, two levels in.
     */
    fun zoomInto(cluster: FartCluster, camera: MapCamera, viewport: MapViewport?): MapCamera {
        val lowest = floor(camera.zoom) + 1
        val highest = MAX_CLUSTER_ZOOM.toFloat().coerceAtLeast(lowest)
        val membersLng = cluster.east - cluster.west
        val membersLat = cluster.north - cluster.south
        val fitted = if (viewport == null || membersLng <= 0.0 || membersLat <= 0.0) {
            camera.zoom + FALLBACK_STEP
        } else {
            val viewLng = if (viewport.crossesAntimeridian) viewport.east + FULL_TURN - viewport.west else viewport.east - viewport.west
            val viewLat = viewport.north - viewport.south
            val scale = min(viewLng * FIT_SHARE / membersLng, viewLat * FIT_SHARE / membersLat)
            camera.zoom + log2(scale).toFloat()
        }
        val zoom = fitted.coerceIn(lowest, highest).coerceIn(MapCamera.MIN_ZOOM, MapCamera.MAX_ZOOM)
        return MapCamera(cluster.lat, cluster.lng, zoom)
    }

    private fun cellOf(fart: MapFart, world: Double): String {
        val x = (fart.lng + FULL_TURN / 2) / FULL_TURN
        val lat = fart.lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT) * PI / (FULL_TURN / 2)
        val y = (1 - ln(tan(lat) + 1 / cos(lat)) / PI) / 2
        val column = floor(x * world / CELL_POINTS).toLong()
        val row = floor(y * world / CELL_POINTS).toLong()
        return "$column:$row"
    }

    private fun List<MapFart>.toCluster(id: String): FartCluster {
        var south = Double.MAX_VALUE
        var west = Double.MAX_VALUE
        var north = -Double.MAX_VALUE
        var east = -Double.MAX_VALUE
        forEach {
            south = min(south, it.lat)
            north = max(north, it.lat)
            west = min(west, it.lng)
            east = max(east, it.lng)
        }
        return FartCluster(
            id = id,
            lat = sumOf { it.lat } / size,
            lng = sumOf { it.lng } / size,
            count = size,
            south = south,
            west = west,
            north = north,
            east = east,
        )
    }
}
