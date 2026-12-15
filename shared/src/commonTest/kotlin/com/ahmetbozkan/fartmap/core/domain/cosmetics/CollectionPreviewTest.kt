package com.ahmetbozkan.fartmap.core.domain.cosmetics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CollectionPreviewTest {
    private fun avatar(id: String, free: Boolean, order: Int, active: Boolean = true) =
        CosmeticItem(id, CosmeticType.AVATAR, id, isFree = free, isActive = active, sortOrder = order)

    private val bean = avatar("bean", free = true, order = 10)
    private val cloud = avatar("cloud", free = true, order = 20)
    private val ghost = avatar("ghost", free = true, order = 25)
    private val king = avatar("king", free = false, order = 30)
    private val crown = avatar("crown", free = false, order = 40)
    private val retired = avatar("retired", free = false, order = 50, active = false)
    private val sound =
        CosmeticItem("sound", CosmeticType.SOUND, "Sound", isFree = false, isActive = true, sortOrder = 1)

    @Test
    fun theWornAvatarComesFirstAndALockedSlotIsKept() {
        val preview =
            collectionPreview(listOf(bean, cloud, ghost, king, crown, sound), owned = emptySet(), worn = "cloud")

        assertEquals(listOf("cloud", "bean", "ghost", "king"), preview.tiles.map { it.id })
        assertTrue(preview.tiles.first().worn)
        assertTrue(preview.tiles.last().locked)
        assertEquals(3, preview.ownedCount)
        assertEquals(5, preview.totalCount)
        assertEquals(2, preview.remaining)
    }

    @Test
    fun fewOwnedLeaveMoreLockedTiles() {
        val preview = collectionPreview(listOf(bean, king, crown), owned = emptySet(), worn = "bean")
        assertEquals(listOf("bean", "king", "crown"), preview.tiles.map { it.id })
    }

    @Test
    fun anOwnedPaidOrRetiredAvatarCountsAsUsable() {
        val preview = collectionPreview(listOf(bean, king, retired), owned = setOf("king", "retired"), worn = "king")
        assertEquals(listOf("king", "bean", "retired"), preview.tiles.map { it.id })
        assertEquals(0, preview.remaining)
        assertTrue(preview.tiles.none { it.locked })
    }

    @Test
    fun anUnseededCatalogShowsTheStarters() {
        val preview = collectionPreview(emptyList(), owned = emptySet(), worn = null)
        assertEquals(listOf("avatar_free_bean", "avatar_free_cloud"), preview.tiles.map { it.id })
        assertEquals(0, preview.remaining)
    }
}
