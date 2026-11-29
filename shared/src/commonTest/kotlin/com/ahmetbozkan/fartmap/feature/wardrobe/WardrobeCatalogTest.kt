package com.ahmetbozkan.fartmap.feature.wardrobe

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.wardrobeEntries
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.wardrobePacks
import kotlin.test.Test
import kotlin.test.assertEquals

/** STORY-01-06-02 acceptance 3: Wardrobe rows, statuses, order, the starter fallback and packs. */
class WardrobeCatalogTest {
    private fun avatar(id: String, free: Boolean, active: Boolean = true, sort: Int = 0) =
        CosmeticItem(id, CosmeticType.AVATAR, "Name $id", isFree = free, isActive = active, sortOrder = sort)

    private fun pack(id: String, ids: List<String>, sort: Int = 0, active: Boolean = true) =
        CosmeticPack(id, "Pack $id", null, ids, sortOrder = sort, isActive = active)

    @Test
    fun rowsCarryTheSharedStatusInSortOrderThenId() {
        val catalog = listOf(
            avatar("z_paid", free = false, sort = 1),
            avatar("a_paid", free = false, sort = 1),
            avatar("free", free = true, sort = 0),
            avatar("owned", free = false, sort = 2),
            avatar("retired", free = false, active = false, sort = 3),
            avatar("retired_owned", free = false, active = false, sort = 4),
            CosmeticItem("snd", CosmeticType.SOUND, "S", true, true, 0),
        )

        val rows = wardrobeEntries(catalog, setOf("owned", "retired_owned"), CosmeticType.AVATAR)

        assertEquals(listOf("free", "a_paid", "z_paid", "owned", "retired_owned"), rows.map { it.item.id })
        assertEquals(
            listOf(
                CosmeticStatus.FREE,
                CosmeticStatus.LOCKED,
                CosmeticStatus.LOCKED,
                CosmeticStatus.OWNED,
                CosmeticStatus.OWNED,
            ),
            rows.map { it.status },
        )
    }

    @Test
    fun withNothingUsableTheStarterItemsComeFirstAndLockedRowsStay() {
        val starterAvatars = StarterCosmetics.items.filter { it.type == CosmeticType.AVATAR }.map { it.id }

        val empty = wardrobeEntries(emptyList(), emptySet(), CosmeticType.AVATAR)
        val onlyPaid = wardrobeEntries(listOf(avatar("paid", free = false)), emptySet(), CosmeticType.AVATAR)

        assertEquals(starterAvatars, empty.map { it.item.id })
        assertEquals(starterAvatars + "paid", onlyPaid.map { it.item.id })
        assertEquals(CosmeticStatus.LOCKED, onlyPaid.last().status)
        assertEquals(setOf(CosmeticStatus.FREE), onlyPaid.dropLast(1).map { it.status }.toSet())
    }

    @Test
    fun packsAreActiveOnlySortedAndNameTheirKnownItems() {
        val catalog = listOf(avatar("a", free = false), avatar("b", free = false))
        val packs = listOf(
            pack("p2", listOf("a", "b"), sort = 2),
            pack("p1", listOf("b", "ghost"), sort = 1),
            pack("off", listOf("a", "b"), active = false),
        )

        val rows = wardrobePacks(packs, catalog, owned = setOf("a", "b"))

        assertEquals(listOf("p1", "p2"), rows.map { it.pack.id })
        assertEquals(listOf("Name b"), rows[0].itemNames)
        assertEquals(CosmeticStatus.LOCKED, rows[0].status) // "ghost" isn't owned: fail closed
        assertEquals(CosmeticStatus.OWNED, rows[1].status)
    }
}
