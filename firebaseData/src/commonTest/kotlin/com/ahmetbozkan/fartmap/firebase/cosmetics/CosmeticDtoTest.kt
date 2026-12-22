package com.ahmetbozkan.fartmap.firebase.cosmetics

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** STORY-01-04-03 acceptance 10. */
class CosmeticDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun item(raw: String) = json.decodeFromString(CosmeticItemDto.serializer(), raw)

    private fun entitlements(raw: String) = json.decodeFromString(EntitlementsDto.serializer(), raw)

    @Test
    fun aCatalogDocMapsFieldByFieldAndIgnoresTheRest() {
        val dto = item(
            """
            {"item_id": "other", "type": "SOUND", "name": "Rolling Thunder", "asset_ref": "sound_free_thunder",
             "is_free": true, "rewarded_unlockable": false, "sort_order": 30, "is_active": true,
             "store_product_id_android": "p1", "updated_at": {"seconds": 1}}
            """,
        )

        assertEquals(
            CosmeticItem(
                id = "sound_free_thunder",
                type = CosmeticType.SOUND,
                name = "Rolling Thunder",
                isFree = true,
                isActive = true,
                sortOrder = 30,
            ),
            dto.toDomain("sound_free_thunder"),
        )
    }

    @Test
    fun aPaidInactiveAvatarKeepsBothFlags() {
        val domain = item("""{"type": "AVATAR", "name": "X", "is_free": false, "is_active": false, "sort_order": 5}""")
            .toDomain("a")

        assertEquals(CosmeticType.AVATAR, domain?.type)
        assertEquals(false, domain?.isFree)
        assertEquals(false, domain?.isActive)
    }

    @Test
    fun anUnknownTypeIsSkipped() {
        assertNull(item("""{"type": "BADGE", "is_free": true, "is_active": true}""").toDomain("b"))
    }

    @Test
    fun missingFieldsAreNeverUsable() {
        assertEquals(CosmeticItemDto(), item("{}"))
        val domain = item("""{"type": "AVATAR"}""").toDomain("a")

        assertEquals(false, domain?.isFree)
        assertEquals(false, domain?.isActive)
    }

    @Test
    fun aPaidItemMapsDescriptionAndRewardedFlag() {
        val domain = item(
            """{"type": "SOUND", "name": "Tuba", "is_free": false, "is_active": true, "sort_order": 110,
               "description": "Brass section, one member.", "rewarded_unlockable": true}""",
        ).toDomain("sound_tuba")

        assertEquals("Brass section, one member.", domain?.description)
        assertEquals(true, domain?.rewardedUnlockable)
    }

    @Test
    fun aMissingDescriptionIsNullAndTheAdFlagDefaultsToFalse() {
        val domain = item("""{"type": "AVATAR", "name": "X"}""").toDomain("a")

        assertNull(domain?.description)
        assertEquals(false, domain?.rewardedUnlockable)
    }

    private fun pack(raw: String) = json.decodeFromString(CosmeticPackDto.serializer(), raw)

    @Test
    fun aPackDocMapsFieldByFieldAndIgnoresTheRest() {
        val dto = pack(
            """
            {"pack_id": "other", "name": "The Royal Court", "description": "Crowns for bums.",
             "item_ids": ["avatar_king", "sound_trumpet"], "store_product_id_android": "pack_royal_court",
             "sort_order": 10, "is_active": true, "updated_at": {"seconds": 1}}
            """,
        )

        assertEquals(
            CosmeticPack(
                id = "pack_royal_court",
                name = "The Royal Court",
                description = "Crowns for bums.",
                itemIds = listOf("avatar_king", "sound_trumpet"),
                sortOrder = 10,
                isActive = true,
            ),
            dto.toDomain("pack_royal_court"),
        )
    }

    @Test
    fun packDefaultsAreInactiveAndInvalidPacksAreSkipped() {
        assertEquals(CosmeticPackDto(), pack("{}"))
        assertNull(pack("{}").toDomain("p"))
        assertNull(pack("""{"name": " ", "item_ids": ["a", "b"], "is_active": true}""").toDomain("p"))
        assertNull(pack("""{"name": "P", "item_ids": ["a"], "is_active": true}""").toDomain("p"))
        assertNull(pack("""{"name": "P", "item_ids": ["a", "a"], "is_active": true}""").toDomain("p"))
        val minimal = pack("""{"name": "P", "item_ids": ["a", "b"]}""").toDomain("p")
        assertEquals(false, minimal?.isActive)
        assertNull(minimal?.description)
    }

    @Test
    fun entitlementsMapToTheGrantedItemIds() {
        val dto = entitlements(
            """
            {"user_id": "u1", "premium_active": false,
             "items": {"avatar_paid_king": {"source": "PURCHASE", "granted_at": {"seconds": 1}},
                       "sound_paid_tuba": {"source": "PURCHASE", "expires_at": null}}}
            """,
        )

        assertEquals(setOf("avatar_paid_king", "sound_paid_tuba"), dto.toDomain().itemIds)
    }

    @Test
    fun noItemsMeansNothingOwned() {
        assertTrue(entitlements("""{"user_id": "u1"}""").toDomain().itemIds.isEmpty())
        assertFalse(entitlements("""{"items": {}}""").toDomain().itemIds.isNotEmpty())
    }

    @Test
    fun allAccessNeedsBothTheFlagAndAnExpiry() {
        val until = Timestamp(1_000, 0)
        fun allAccess(active: Boolean, expiry: Timestamp?) =
            EntitlementsDto(premiumActive = active, premiumExpiresAt = expiry).toDomain().allAccessUntilMillis

        assertEquals(1_000_000, allAccess(active = true, expiry = until))
        assertNull(allAccess(active = false, expiry = until))
        assertNull(allAccess(active = true, expiry = null))
    }
}
