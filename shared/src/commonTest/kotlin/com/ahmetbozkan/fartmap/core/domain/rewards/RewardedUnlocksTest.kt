package com.ahmetbozkan.fartmap.core.domain.rewards

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RewardedUnlocksTest {
    private fun token(id: String, item: String = "king", expires: Long = 100, usable: Boolean = true) =
        UnlockToken(id, item, expires, usable)

    private fun item(id: String, free: Boolean = false, active: Boolean = true) =
        CosmeticItem(id, CosmeticType.AVATAR, id, isFree = free, isActive = active, sortOrder = 1)

    @Test
    fun theUsableTokenThatExpiresFirstIsPicked() {
        val unlocks = RewardedUnlocks(
            listOf(token("late", expires = 300), token("used", expires = 50, usable = false), token("soon")),
        )
        assertEquals("soon", unlocks.usableFor("king")?.id)
        assertNull(unlocks.usableFor("tuba"))
    }

    @Test
    fun usedTokensStillCountTowardTheRollingCap() {
        val two = RewardedUnlocks(listOf(token("a", expires = 100, usable = false), token("b", expires = 200)))
        assertNull(two.nextSlotAtMillis(3))
        val three = RewardedUnlocks(two.tokens + token("c", expires = 300))
        assertEquals(100, three.nextSlotAtMillis(3))
        // With a cap lowered to 1, all three have to expire first.
        assertEquals(300, three.nextSlotAtMillis(1))
        assertEquals(Long.MAX_VALUE, RewardedUnlocks().nextSlotAtMillis(0))
    }

    @Test
    fun aTokenIsNamedOnlyForAnActivePaidItemTheUserDoesNotOwn() {
        val unlocks = RewardedUnlocks(listOf("king", "owned", "free", "retired").map { token("t-$it", it) })
        val catalog = listOf(item("king"), item("owned"), item("free", free = true), item("retired", active = false))
        assertEquals(mapOf("king" to token("t-king")), tokensByItem(unlocks, catalog, owned = setOf("owned")))
    }
}
