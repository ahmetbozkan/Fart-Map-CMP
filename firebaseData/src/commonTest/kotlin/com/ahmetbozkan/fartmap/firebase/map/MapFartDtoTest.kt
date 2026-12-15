package com.ahmetbozkan.fartmap.firebase.map

import com.ahmetbozkan.fartmap.core.domain.fart.HiddenReason
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MapFartDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(raw: String) = json.decodeFromString(MapFartDto.serializer(), raw)

    @Test
    fun aPublicDocMapsFieldByFieldAndIgnoresTheRest() {
        val doc = decode(
            """
            {"fart_id": "f1", "author_user_id": "u1", "public_lat": 41.0123, "public_lng": 28.9876,
             "coarse_location_key": "sxk97b", "flavor_level": 4, "timestamp_epoch_ms": 1764000000000,
             "visibility_mode": "PUBLIC", "reaction_breakdown": {"DEAD": 2}, "is_hidden": false}
            """,
        )

        assertEquals(
            MapFart(
                id = "f1",
                authorUid = "u1",
                lat = 41.0123,
                lng = 28.9876,
                flavorLevel = 4,
                timestampEpochMs = 1_764_000_000_000,
                visibility = VisibilityMode.PUBLIC,
                reactionBreakdown = mapOf(ReactionType.DEAD to 2),
            ),
            doc.toDomain("f1"),
        )
    }

    @Test
    fun aFriendsListCopyMapsLikeAFartWithNoCounts() {
        // A users/{uid}/friend_farts copy (DataContracts §3.5b): the marker fields only, FOLLOWERS allowed.
        val copy = decode(
            """
            {"fart_id": "f2", "author_user_id": "friend", "public_lat": 41.5, "public_lng": 29.1,
             "coarse_location_key": "sxk97c", "timestamp_epoch_ms": 1764000000001, "avatar_id": "av", "flavor_level": 2,
             "intensity_value": 3, "visibility_mode": "FOLLOWERS", "description_text": "brrt", "sound_id": "s1"}
            """,
        )

        val fart = copy.toDomain("f2")

        assertEquals(VisibilityMode.FOLLOWERS, fart.visibility)
        assertEquals(
            listOf("friend", "av", "s1", "brrt"),
            listOf(fart.authorUid, fart.avatarId, fart.soundId, fart.description)
        )
        assertEquals(0, fart.reactionCount)
        assertTrue(fart.reactionBreakdown.isEmpty())
        assertFalse(fart.isHidden)
    }

    @Test
    fun pendingComesFromSnapshotMetadataNotTheDoc() {
        val doc = decode("""{"author_user_id": "u1", "is_pending": false}""")

        assertTrue(doc.toDomain("f1", isPending = true).isPending)
        assertFalse(doc.toDomain("f1").isPending)
    }

    @Test
    fun theDocumentIdIsTheFartId() {
        assertEquals("doc-id", decode("""{"fart_id": "other"}""").toDomain("doc-id").id)
    }

    @Test
    fun anUnknownVisibilityReadsAsPrivate() {
        // Mandatory regression (LocalData.md §6): unknown enum values decode to the safe value.
        assertEquals(VisibilityMode.PRIVATE, decode("""{"visibility_mode": "FRIENDS"}""").toDomain("f").visibility)
        assertEquals(VisibilityMode.FOLLOWERS, decode("""{"visibility_mode": "FOLLOWERS"}""").toDomain("f").visibility)
    }

    @Test
    fun descriptionAndIntensityMapToTheSheetFields() {
        val fart = decode("""{"description_text": "Bean soup, again", "intensity_value": 0.7}""").toDomain("f")

        assertEquals("Bean soup, again", fart.description)
        assertEquals(0.7, fart.intensity)
    }

    @Test
    fun theSoundIdMapsAndABlankOrMissingOneIsNull() {
        assertEquals("sound_free_thunder", decode("""{"sound_id": "sound_free_thunder"}""").toDomain("f").soundId)
        assertNull(decode("""{"sound_id": "  "}""").toDomain("f").soundId)
        assertNull(decode("""{"sound_id": null}""").toDomain("f").soundId)
        assertNull(decode("{}").toDomain("f").soundId)
    }

    @Test
    fun avatarIdMapsAndBlankIsNull() {
        assertEquals("avatar_free_pear", decode("""{"avatar_id": "avatar_free_pear"}""").toDomain("f").avatarId)
        assertNull(decode("""{"avatar_id": ""}""").toDomain("f").avatarId)
        assertNull(decode("""{"avatar_id": "  "}""").toDomain("f").avatarId)
        assertNull(decode("""{"avatar_id": null}""").toDomain("f").avatarId)
        assertNull(decode("{}").toDomain("f").avatarId)
    }

    @Test
    fun aBlankOrMissingDescriptionIsNull() {
        assertNull(decode("""{"description_text": "   "}""").toDomain("f").description)
        assertNull(decode("{}").toDomain("f").description)
    }

    @Test
    fun intensityIsClampedToTheContractRange() {
        assertEquals(1.0, decode("""{"intensity_value": 7.5}""").toDomain("f").intensity)
        assertEquals(0.0, decode("""{"intensity_value": -2}""").toDomain("f").intensity)
        assertEquals(0.0, decode("{}").toDomain("f").intensity)
    }

    @Test
    fun missingFieldsDecodeToDefaults() {
        val fart = decode("{}").toDomain("f")

        assertEquals(MapFartDto(), decode("{}"))
        assertEquals(VisibilityMode.PRIVATE, fart.visibility)
        assertEquals(1, fart.flavorLevel)
    }

    @Test
    fun reactionCountsMapFromTheParentDocAndUnknownTypesAreDropped() {
        val fart = decode(
            """{"reaction_count": 5, "reaction_breakdown": {"DEAD": 3, "LEGEND": 2, "WOW": 9}}""",
        ).toDomain("f1")

        assertEquals(5, fart.reactionCount)
        assertEquals(mapOf(ReactionType.DEAD to 3, ReactionType.LEGEND to 2), fart.reactionBreakdown)
    }

    @Test
    fun fartFlagsDecodeAndMissingOnesFailClosed() {
        val flags = json.decodeFromString(
            FartFlagsDto.serializer(),
            """{"is_hidden": false, "is_removed": false, "author_user_id": "u1"}""",
        )
        assertEquals(FartFlagsDto(isHidden = false, isRemoved = false), flags)

        // A doc without the flags reads as hidden and removed (STORY-01-08-04): a deep link never opens it for others.
        val missing = json.decodeFromString(FartFlagsDto.serializer(), "{}")
        assertEquals(FartFlagsDto(isHidden = true, isRemoved = true), missing)
    }

    @Test
    fun absentOrNegativeReactionCountsReadAsZero() {
        assertEquals(0, decode("{}").toDomain("f1").reactionCount)
        assertEquals(emptyMap(), decode("{}").toDomain("f1").reactionBreakdown)

        val clamped = decode("""{"reaction_count": -2, "reaction_breakdown": {"RIP": -1}}""").toDomain("f1")
        assertEquals(0, clamped.reactionCount)
        assertEquals(mapOf(ReactionType.RIP to 0), clamped.reactionBreakdown)
    }

    @Test
    fun anOfficialDocByTheReservedAuthorIsOfficial() {
        val official = decode(
            """{"author_user_id": "fart_map_official", "is_official": true, "visibility_mode": "PUBLIC",
                "public_lat": 41.0086, "public_lng": 28.9802, "description_text": "Sultan's breeze"}""",
        ).toDomain("official_hagia")

        assertEquals(
            MapFart(
                id = "official_hagia",
                authorUid = MapFart.OFFICIAL_AUTHOR_UID,
                lat = 41.0086,
                lng = 28.9802,
                flavorLevel = 1,
                timestampEpochMs = 0,
                visibility = VisibilityMode.PUBLIC,
                description = "Sultan's breeze",
                isOfficial = true,
            ),
            official,
        )
    }

    @Test
    fun theOfficialFlagNeedsTheReservedAuthorAndDefaultsToFalse() {
        assertFalse(decode("""{"author_user_id": "u1", "is_official": true}""").toDomain("f").isOfficial)
        assertFalse(decode("""{"author_user_id": "fart_map_official"}""").toDomain("f").isOfficial)
        assertFalse(decode("{}").toDomain("f").isOfficial)
    }

    /** fart-detail decision 9: an own fart hidden after reports carries the flag; missing is not hidden. */
    @Test
    fun theHiddenFlagMapsAndDefaultsToFalse() {
        assertTrue(decode("""{"author_user_id": "u1", "is_hidden": true}""").toDomain("f").isHidden)
        assertFalse(decode("""{"author_user_id": "u1", "is_hidden": false}""").toDomain("f").isHidden)
        assertFalse(decode("""{"author_user_id": "u1"}""").toDomain("f").isHidden)
    }

    /** log-sheet decision 13: the reason maps for a hidden fart; unknown is OTHER; ignored when not hidden. */
    @Test
    fun theHiddenReasonMapsOnlyForHiddenFarts() {
        val filter = """{"author_user_id": "u1", "is_hidden": true, "hidden_reason": "BANNED_TERM"}"""
        assertEquals(HiddenReason.BANNED_TERM, decode(filter).toDomain("f").hiddenReason)
        val other = """{"author_user_id": "u1", "is_hidden": true, "hidden_reason": "SOMETHING_NEW"}"""
        assertEquals(HiddenReason.OTHER, decode(other).toDomain("f").hiddenReason)
        assertNull(decode("""{"author_user_id": "u1", "is_hidden": true}""").toDomain("f").hiddenReason)
        val shown = """{"author_user_id": "u1", "is_hidden": false, "hidden_reason": "BANNED_TERM"}"""
        assertNull(decode(shown).toDomain("f").hiddenReason)
    }
}
