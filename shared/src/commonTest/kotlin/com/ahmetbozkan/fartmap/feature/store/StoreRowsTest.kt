package com.ahmetbozkan.fartmap.feature.store

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfLabel
import com.ahmetbozkan.fartmap.feature.store.presentation.PriceTag
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreRow
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreSection
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreState
import com.ahmetbozkan.fartmap.feature.store.presentation.indexOfItem
import com.ahmetbozkan.fartmap.feature.store.presentation.priceTag
import com.ahmetbozkan.fartmap.feature.store.presentation.rows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The page's rows, top to bottom, and where an item is (store decisions 1, 6, 11, 12 and 13). */
class StoreRowsTest {
    private fun items(type: CosmeticType, vararg ids: String) =
        ids.map { ShelfItem(CosmeticItem(it, type, it, false, true, 0), ShelfLabel.LOCKED) }

    private val state = StoreState(
        isLoading = false,
        packs = emptyList(),
        avatars = items(CosmeticType.AVATAR, "a1", "a2", "a3", "a4"),
        sounds = items(CosmeticType.SOUND, "s1", "s2"),
    )

    @Test
    fun avatarsShareRowsOfThreeAndSoundsHaveTheirOwn() {
        val rows = state.rows(offersAllAccess = false)

        assertEquals(
            listOf("header:AVATARS", "avatars:a1", "avatars:a4", "header:SOUNDS", "sound:s1", "sound:s2"),
            rows.map { it.key },
        )
        assertEquals(1, rows.indexOfItem("a3"))
        assertEquals(5, rows.indexOfItem("s2"))
        assertNull(rows.indexOfItem("gone"))
    }

    @Test
    fun anItemIsFoundBelowWhateverIsOnTop() {
        val rows = state.copy(isOffline = true, hasAllAccess = true, packs = null).rows(offersAllAccess = false)

        assertEquals(
            listOf(
                StoreRow.Offline,
                StoreRow.AllAccess(isOn = true),
                StoreRow.Header(StoreSection.PACKS),
                StoreRow.Packs(null),
            ),
            rows.take(4),
        )
        assertEquals(8, rows.indexOfItem("s1"))
    }

    @Test
    fun theOfferNeedsAPaywallAndASubscriberNeverSeesIt() {
        assertTrue(state.rows(offersAllAccess = false).none { it is StoreRow.AllAccess })
        assertEquals(StoreRow.AllAccess(isOn = false), state.rows(offersAllAccess = true).first())
        assertEquals(
            StoreRow.AllAccess(isOn = true),
            state.copy(hasAllAccess = true).rows(offersAllAccess = true).first(),
        )
    }

    @Test
    fun aPriceIsTheStoresOwnOrALock() {
        val priced = state.copy(prices = mapOf("a1" to "€0,99"))

        assertEquals(PriceTag.Loading, state.priceTag("a1"))
        assertEquals(PriceTag.Price("€0,99"), priced.priceTag("a1"))
        assertEquals(PriceTag.Lock, priced.priceTag("a2"))
        assertEquals(PriceTag.Lock, priced.copy(isOffline = true).priceTag("a1"))
    }
}
