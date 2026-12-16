package com.ahmetbozkan.fartmap.firebase.follow

import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowGate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRequest
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FollowDocsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun theEdgeIdIsFromUnderscoreTo() {
        assertEquals("a_b", FollowDocs.relId("a", "b"))
    }

    @Test
    fun aCreateCarriesTheRequesterBandAsFromMinor() {
        val teen = FollowDocs.create("t", "u", FollowDocs.PENDING, AgeBand.TEEN)
        val adult = FollowDocs.create("a", "u", FollowDocs.APPROVED, AgeBand.ADULT)

        assertTrue(teen.fromMinor)
        assertEquals(listOf("t", "u", "PENDING"), listOf(teen.fromUserId, teen.toUserId, teen.status))
        assertFalse(adult.fromMinor)
        assertEquals(Timestamp.ServerTimestamp, adult.requestedAt)
    }

    @Test
    fun aDeclineIsAddressedFromRequesterToTarget() {
        val decline = FollowDocs.decline("req", "owner")

        assertEquals(listOf("req", "owner"), listOf(decline.fromUserId, decline.toUserId))
        assertEquals(Timestamp.ServerTimestamp, decline.declinedAt)
    }

    @Test
    fun onlyATeensRefusedInstantFollowBecomesARequest() {
        assertTrue(FollowDocs.shouldAskInstead(AppError.PermissionDenied, AgeBand.TEEN))
        assertFalse(FollowDocs.shouldAskInstead(AppError.PermissionDenied, AgeBand.ADULT))
        assertFalse(FollowDocs.shouldAskInstead(AppError.Timeout, AgeBand.TEEN))
        assertFalse(FollowDocs.shouldAskInstead(null, AgeBand.TEEN))
    }

    @Test
    fun theStateFailsClosedOnAnUnknownStatus() {
        fun edge(status: String) = FollowReadDto(fromUserId = "a", toUserId = "b", status = status)

        assertEquals(FollowState.FOLLOWING, FollowDocs.state(edge("APPROVED")))
        assertEquals(FollowState.REQUESTED, FollowDocs.state(edge("PENDING")))
        assertEquals(FollowState.NONE, FollowDocs.state(edge("REJECTED")))
        assertEquals(FollowState.NONE, FollowDocs.state(null))
    }

    @Test
    fun requestsLeaveOutDeclinedBlankAndNonPendingOnes() {
        val pending = listOf(
            FollowReadDto("r1", "o", "PENDING"),
            FollowReadDto("r2", "o", "PENDING"),
            FollowReadDto("", "o", "PENDING"),
            FollowReadDto("r3", "o", "APPROVED"),
            null,
        )

        assertEquals(listOf(FollowRequest("r1", null)), FollowDocs.requests(pending, declinedFrom = setOf("r2")))
    }

    @Test
    fun aReadEdgeDecodesItsFieldsAndIgnoresTheRest() {
        val edge = json.decodeFromString(
            FollowReadDto.serializer(),
            """{"from_user_id": "a", "to_user_id": "b", "status": "APPROVED", "from_minor": false}""",
        )

        assertEquals(FollowReadDto("a", "b", "APPROVED"), edge)
    }

    @Test
    fun countsDefaultToZeroAndNeverGoNegative() {
        assertEquals(FollowCounts(3, 0), FollowDocs.counts(FollowCountsDto(followerCount = 3, followingCount = -1)))
        assertEquals(FollowCounts(), FollowDocs.counts(null))
        assertEquals(
            FollowCountsDto(7, 2),
            json.decodeFromString(
                FollowCountsDto.serializer(),
                """{"follower_count": 7, "following_count": 2, "x": 1}"""
            ),
        )
    }

    @Test
    fun theGateFailsClosedOnAMissingOrUnknownMode() {
        assertEquals(FollowGate.OPEN, FollowDocs.gate(FollowGateDto("OPEN")))
        assertEquals(FollowGate.REQUEST, FollowDocs.gate(FollowGateDto("REQUEST")))
        assertEquals(FollowGate.NONE, FollowDocs.gate(FollowGateDto("open")))
        assertEquals(FollowGate.NONE, FollowDocs.gate(FollowGateDto()))
        assertEquals(FollowGate.NONE, FollowDocs.gate(null))
    }

    @Test
    fun aRefusedGateReadMeansNoButtonButOtherFailuresStayFailures() {
        assertEquals(AppResult.Success(FollowGate.NONE), FollowDocs.gateAfter(AppError.PermissionDenied))
        assertEquals(AppResult.Failure(AppError.Timeout), FollowDocs.gateAfter(AppError.Timeout))
        assertEquals(
            AppResult.Failure(AppError.NetworkUnavailable),
            FollowDocs.gateAfter(AppError.NetworkUnavailable),
        )
    }
}
