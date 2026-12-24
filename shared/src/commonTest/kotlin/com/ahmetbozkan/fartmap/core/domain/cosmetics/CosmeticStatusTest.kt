package com.ahmetbozkan.fartmap.core.domain.cosmetics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** STORY-01-06-02 acceptance 2: one status rule for pickers, the Store and the unlock sheet. */
class CosmeticStatusTest {
    private fun item(id: String, free: Boolean, active: Boolean) =
        CosmeticItem(id, CosmeticType.AVATAR, "Name $id", isFree = free, isActive = active, sortOrder = 0)

    private fun pack(vararg ids: String, active: Boolean = true) =
        CosmeticPack("p", "Pack", null, ids.toList(), sortOrder = 0, isActive = active)

    @Test
    fun freeAndActiveIsFree() {
        assertEquals(CosmeticStatus.FREE, cosmeticStatus(item("a", free = true, active = true), emptySet()))
    }

    @Test
    fun ownedIsOwnedEvenWhenRetired() {
        assertEquals(CosmeticStatus.OWNED, cosmeticStatus(item("a", free = false, active = true), setOf("a")))
        assertEquals(CosmeticStatus.OWNED, cosmeticStatus(item("a", free = false, active = false), setOf("a")))
        assertEquals(CosmeticStatus.OWNED, cosmeticStatus(item("a", free = true, active = false), setOf("a")))
    }

    @Test
    fun activePaidNotOwnedIsLocked() {
        assertEquals(CosmeticStatus.LOCKED, cosmeticStatus(item("a", free = false, active = true), setOf("b")))
    }

    @Test
    fun inactiveAndNotOwnedIsHidden() {
        assertNull(cosmeticStatus(item("a", free = false, active = false), emptySet()))
        assertNull(cosmeticStatus(item("a", free = true, active = false), emptySet()))
    }

    @Test
    fun aPackIsOwnedOnlyWhenEveryItemIsOwned() {
        assertEquals(CosmeticStatus.OWNED, packStatus(pack("a", "b"), setOf("a", "b", "c")))
        assertEquals(CosmeticStatus.LOCKED, packStatus(pack("a", "b"), setOf("a")))
        assertEquals(CosmeticStatus.LOCKED, packStatus(pack("a", "b"), emptySet()))
    }

    @Test
    fun anEmptyPackFailsClosed() {
        assertEquals(CosmeticStatus.LOCKED, packStatus(pack(), emptySet()))
        assertEquals(CosmeticStatus.LOCKED, packStatus(pack(), setOf("a")))
    }

    @Test
    fun aPackItemMissingFromTheCatalogStillHasToBeOwned() {
        // `ghost` isn't in any catalog; the rule only looks at the owned set, so the pack stays locked.
        assertEquals(CosmeticStatus.LOCKED, packStatus(pack("a", "ghost"), setOf("a")))
        assertEquals(CosmeticStatus.OWNED, packStatus(pack("a", "ghost"), setOf("a", "ghost")))
    }

    @Test
    fun unlockTargetKeysDistinguishItemsFromPacks() {
        assertEquals("item:x", UnlockTarget.Item("x").key)
        assertEquals("pack:x", UnlockTarget.Pack("x").key)
    }
}
