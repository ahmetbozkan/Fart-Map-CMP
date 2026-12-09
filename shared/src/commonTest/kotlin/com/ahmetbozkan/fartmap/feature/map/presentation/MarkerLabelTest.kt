package com.ahmetbozkan.fartmap.feature.map.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.platform.MapMarker
import kotlin.test.Test
import kotlin.test.assertEquals

class MarkerLabelTest {
    private val now = 1_764_000_000_000L

    private val fart = MapFart("f1", "me", 41.01, 28.97, 3, now, VisibilityMode.PUBLIC)

    @Test
    fun aPendingFartBecomesAFadedMarkerAnnouncedAsPosting() {
        val pending = fart.copy(isPending = true)
        val marker = pending.toMarker(
            label = "Your level-3 fart, just now",
            pendingLabel = "Your level-3 fart, just now, posting"
        )

        assertEquals(
            MapMarker("f1", 41.01, 28.97, "Your level-3 fart, just now, posting", isPending = true),
            marker,
        )
    }

    @Test
    fun aSyncedFartKeepsItsLabel() {
        val marker = fart.toMarker(
            label = "A level-3 fart, just now",
            pendingLabel = "A level-3 fart, just now, posting"
        )

        assertEquals(MapMarker("f1", 41.01, 28.97, "A level-3 fart, just now", isPending = false), marker)
    }
}
