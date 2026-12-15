package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.NotificationType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeepLinkParserTest {

    @Test
    fun followPushLinksParseToTheirTargets() {
        assertEquals(
            SocialLink.User("Uid28chars0123456789abcdefgh", NotificationType.FOLLOW_ACCEPTED),
            DeepLinkParser.parseSocialPush("fartmap://user/Uid28chars0123456789abcdefgh", "follow_accepted"),
        )
        assertEquals(
            SocialLink.Followers(NotificationType.FOLLOW_REQUEST),
            DeepLinkParser.parseSocialPush(" FARTMAP://followers/ ", "follow_request"),
        )
        listOf(
            "fartmap://user/../users",
            "fartmap://user/a/b",
            "fartmap://user/",
            "fartmap://followers/x",
            "https://user/abc",
            "fartmap://fart/abc",
            null,
        ).forEach { assertNull(DeepLinkParser.parseSocialPush(it, "new_follower"), "link=$it") }
    }

    @Test
    fun aFartLinkGivesItsId() {
        assertEquals(FartLink("abc123XYZ", DeepLinkOrigin.Link), DeepLinkParser.parseUrl("fartmap://fart/abc123XYZ"))
    }

    @Test
    fun aFirestoreAutoIdAndASeedIdAreValid() {
        val autoId = "Ab3dEf6hIj9lMn2pQr5t"
        assertEquals(autoId, DeepLinkParser.parseUrl("fartmap://fart/$autoId")?.fartId)
        assertEquals("seed_fart_001", DeepLinkParser.parseUrl("fartmap://fart/seed_fart_001")?.fartId)
    }

    @Test
    fun schemeAndHostMatchIgnoringCaseAndOneTrailingSlashIsAllowed() {
        assertEquals("abc", DeepLinkParser.parseUrl("FARTMAP://Fart/abc")?.fartId)
        assertEquals("abc", DeepLinkParser.parseUrl("fartmap://fart/abc/")?.fartId)
        assertEquals("abc", DeepLinkParser.parseUrl("  fartmap://fart/abc  ")?.fartId)
    }

    @Test
    fun anythingElseIsRejected() {
        val rejected = listOf(
            "https://fart/x",
            "fartmap://user/x",
            "fartmap:/fart/x",
            "fartmap://fart",
            "fartmap://fart/",
            "fartmap://fart//",
            "fartmap://fart/a/b",
            "fartmap://fart/..",
            "fartmap://fart/a.b",
            "fartmap://fart/a%2Fb",
            "fartmap://fart/a?x=1",
            "fartmap://fart/a#b",
            "fartmap://fart/a b",
            "fartmap://fart/_x",
            "fartmap://fart/-x",
            "fartmap://fart/__x__",
            "fartmap://fart/" + "a".repeat(DeepLinkParser.MAX_ID_LENGTH + 1),
            "",
            "   ",
            null,
        )
        rejected.forEach { assertNull(DeepLinkParser.parseUrl(it), "should reject: $it") }
    }

    @Test
    fun theLongestAllowedIdIsValid() {
        val id = "a".repeat(DeepLinkParser.MAX_ID_LENGTH)
        assertEquals(id, DeepLinkParser.parseUrl("fartmap://fart/$id")?.fartId)
    }

    @Test
    fun aPushLinkCarriesItsType() {
        assertEquals(
            FartLink("abc", DeepLinkOrigin.Push(NotificationType.REACTION)),
            DeepLinkParser.parsePush("fartmap://fart/abc", "reaction"),
        )
        val unknown = DeepLinkOrigin.Push(NotificationType.UNKNOWN)
        listOf("other", null, "unknown", "REACTION").forEach { type ->
            assertEquals(unknown, DeepLinkParser.parsePush("fartmap://fart/abc", type)?.origin, "type: $type")
        }
    }

    @Test
    fun aPushLinkIsValidatedLikeAUrl() {
        assertNull(DeepLinkParser.parsePush("fartmap://fart/..", "reaction"))
        assertNull(DeepLinkParser.parsePush(null, "reaction"))
    }

    @Test
    fun theRejectReasonIsACategory() {
        assertEquals("scheme", DeepLinkParser.rejectReason("https://fart/x"))
        assertEquals("scheme", DeepLinkParser.rejectReason(null))
        assertEquals("id", DeepLinkParser.rejectReason("fartmap://fart/a.b"))
    }
}
