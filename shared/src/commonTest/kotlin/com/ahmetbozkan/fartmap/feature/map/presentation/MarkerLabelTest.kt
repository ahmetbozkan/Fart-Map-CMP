package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.design.components.BubbleSize
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.map.RegionBubble
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.platform.MapMarker
import com.ahmetbozkan.fartmap.core.platform.MarkerStyle
import com.ahmetbozkan.fartmap.feature.map.domain.FartCluster
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MarkerLabelTest {
    private val now = 1_764_000_000_000L

    private val fart = MapFart("f1", "me", 41.01, 28.97, 3, now, VisibilityMode.PUBLIC, avatarId = "avatar_free_bean")

    @Test
    fun aPendingFartBecomesAFadedMarkerAnnouncedAsPosting() {
        val marker = fart.copy(isPending = true).toMarker(
            label = "Your level-3 fart, less than an hour ago",
            pendingLabel = "Your level-3 fart, less than an hour ago, posting",
            uid = "me",
            officialTag = "OFFICIAL",
        )

        assertEquals(
            MapMarker(
                "f1",
                41.01,
                28.97,
                "Your level-3 fart, less than an hour ago, posting",
                style = MarkerStyle.Fart(avatarId = "avatar_free_bean", flavorStep = 3, mine = true),
                isPending = true,
            ),
            marker,
        )
    }

    @Test
    fun someoneElsesFartKeepsItsLabelAndDoesNotGlow() {
        val marker = fart.copy(authorUid = "other", avatarId = null)
            .toMarker(label = "A level-3 fart", pendingLabel = "unused", uid = "me", officialTag = "OFFICIAL")

        assertEquals(
            MapMarker("f1", 41.01, 28.97, "A level-3 fart", style = MarkerStyle.Fart(avatarId = null, 3, mine = false)),
            marker,
        )
    }

    @Test
    fun anOfficialFartGetsTheGoldLookWithNoAvatarOrFlavor() {
        val official = fart.copy(authorUid = MapFart.OFFICIAL_AUTHOR_UID, isOfficial = true)
            .toMarker(label = "Fart Map Official: hi", pendingLabel = "unused", uid = "me", officialTag = "OFFICIAL")

        assertEquals(MarkerStyle.Official(glyph = "🏛️", tag = "OFFICIAL"), official.style)
    }

    @Test
    fun clustersRegionsAndTheDotKeepIdsApartFromFarts() {
        val cluster = FartCluster(
            "cluster:12:1:2",
            41.0,
            29.0,
            12,
            40.9,
            28.9,
            41.1,
            29.1
        ).toMarker("12", "12 farts here")
        val region = RegionBubble("sxk9", 4, 41.0, 28.9, 312).toMarker("312", "312 farts this week")
        val me = DeviceLocation(41.05, 29.02).toMeMarker("You are here")

        assertEquals(MarkerStyle.Cluster(12, "12"), cluster.style)
        assertEquals(MarkerStyle.Region("312", BubbleSize.Large), region.style)
        assertEquals("region:sxk9", region.id)
        assertEquals(MarkerStyle.Me, me.style)
        assertNotEquals(fart.id, me.id)
    }

    @Test
    fun bubbleSizesGrowWithTheCount() {
        assertEquals(BubbleSize.Small, BubbleSize.forCount(1))
        assertEquals(BubbleSize.Small, BubbleSize.forCount(9))
        assertEquals(BubbleSize.Medium, BubbleSize.forCount(10))
        assertEquals(BubbleSize.Large, BubbleSize.forCount(100))
    }
}
