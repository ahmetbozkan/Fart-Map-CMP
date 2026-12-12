package com.ahmetbozkan.fartmap.feature.map.domain

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Explore-map decision 4: one shared clustering pass. */
class MarkerClusteringTest {
    private fun fart(id: String, lat: Double, lng: Double, isOfficial: Boolean = false) =
        MapFart(id, "u", lat, lng, 3, 0, VisibilityMode.PUBLIC, isOfficial = isOfficial)

    // Three farts within ~100 m, and one ~5 km away.
    private val near = listOf(fart("a", 41.0100, 28.9700), fart("b", 41.0105, 28.9706), fart("c", 41.0098, 28.9709))
    private val far = fart("d", 41.0500, 29.0300)

    @Test
    fun fartsCloseTogetherAtCityZoomBecomeOneClusterAtTheirMeanPoint() {
        val result = MarkerClustering.cluster(near + far, zoom = 12f)

        assertEquals(listOf("d"), result.singles.map { it.id })
        val cluster = result.clusters.single()
        assertEquals(3, cluster.count)
        assertEquals((41.0100 + 41.0105 + 41.0098) / 3, cluster.lat, 1e-9)
        assertEquals((28.9700 + 28.9706 + 28.9709) / 3, cluster.lng, 1e-9)
        assertEquals(41.0098, cluster.south)
        assertEquals(41.0105, cluster.north)
        assertEquals(28.9700, cluster.west)
        assertEquals(28.9709, cluster.east)
        assertTrue(cluster.id.startsWith(MarkerClustering.ID_PREFIX))
    }

    @Test
    fun atStreetLevelAndBeyondNothingClusters() {
        val result = MarkerClustering.cluster(near + far, zoom = MarkerClustering.MAX_CLUSTER_ZOOM.toFloat())

        assertEquals(listOf("a", "b", "c", "d"), result.singles.map { it.id })
        assertTrue(result.clusters.isEmpty())
    }

    @Test
    fun zoomedOutFarApartFartsMergeToo() {
        val result = MarkerClustering.cluster(near + far, zoom = 7f)

        assertEquals(4, result.clusters.single().count)
        assertTrue(result.singles.isEmpty())
    }

    @Test
    fun theGridFollowsWholeZoomLevelsSoAPinchInBetweenChangesNothing() {
        assertEquals(MarkerClustering.cluster(near + far, 12.1f), MarkerClustering.cluster(near + far, 12.9f))
    }

    @Test
    fun keptApartFartsAreNeverFoldedIn() {
        val official = fart("o", 41.0101, 28.9701, isOfficial = true)

        val result = MarkerClustering.cluster(near + official, zoom = 12f) { it.isOfficial || it.id == "a" }

        assertEquals(listOf("a", "o"), result.singles.map { it.id })
        assertEquals(2, result.clusters.single().count)
    }

    @Test
    fun aLoneFartStaysAFartAndNothingInGivesNothingOut() {
        assertEquals(Clustered(listOf(far), emptyList()), MarkerClustering.cluster(listOf(far), 12f))
        assertEquals(Clustered.EMPTY, MarkerClustering.cluster(emptyList(), 12f))
    }

    @Test
    fun idsAreStableForTheSameCellAndZoom() {
        val once = MarkerClustering.cluster(near, 12f).clusters.single().id
        val again = MarkerClustering.cluster(near.reversed(), 12f).clusters.single().id

        assertEquals(once, again)
    }

    @Test
    fun tappingAClusterZoomsToFitItsMembersAtLeastOneLevelIn() {
        val cluster = MarkerClustering.cluster(near, 12f).clusters.single()
        val camera = MapCamera(41.0, 28.97, 12f)
        val viewport = MapViewport(south = 40.92, west = 28.80, north = 41.10, east = 29.15)

        val target = MarkerClustering.zoomInto(cluster, camera, viewport)

        assertEquals(cluster.lat, target.lat)
        assertEquals(cluster.lng, target.lng)
        assertTrue(target.zoom >= 13f, "at least one level in, was ${target.zoom}")
        assertTrue(target.zoom <= MarkerClustering.MAX_CLUSTER_ZOOM.toFloat())
    }

    @Test
    fun aClusterOfOnePointOrWithNoViewportZoomsTwoLevelsIn() {
        val stacked = MarkerClustering.cluster(
            listOf(fart("a", 41.0, 29.0), fart("b", 41.0, 29.0)),
            12f
        ).clusters.single()

        assertEquals(14f, MarkerClustering.zoomInto(stacked, MapCamera(41.0, 29.0, 12f), viewport = null).zoom)
        assertEquals(
            MarkerClustering.MAX_CLUSTER_ZOOM.toFloat(),
            MarkerClustering.zoomInto(stacked, MapCamera(41.0, 29.0, 16.5f), viewport = null).zoom,
        )
    }
}
