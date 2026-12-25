package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowGate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowOutcome
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRequest
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * An in-memory follow graph: [follow] answers [followResult] and, on success, records the edge, so the state, list
 * and count flows follow it. Every other write answers [writeResult] and is recorded in [calls].
 */
class FakeFollowRepository : FollowRepository {
    /** (from, to) → state. */
    val edges = MutableStateFlow<Map<Pair<String, String>, FollowState>>(emptyMap())
    val requests = MutableStateFlow<Map<String, List<FollowRequest>>>(emptyMap())
    val counts = MutableStateFlow<Map<String, FollowCounts>>(emptyMap())
    val calls = mutableListOf<String>()
    var followResult: AppResult<FollowOutcome> = AppResult.Success(FollowOutcome.FOLLOWING)
    var writeResult: AppResult<Unit> = AppResult.Success(Unit)

    override fun observeFollowState(viewerUid: String, targetUid: String): Flow<FollowState> =
        edges.map { it[viewerUid to targetUid] ?: FollowState.NONE }

    override suspend fun follow(viewerUid: String, targetUid: String, viewerBand: AgeBand): AppResult<FollowOutcome> {
        calls += "follow:$targetUid"
        val result = followResult
        if (result is AppResult.Success) {
            val state = if (result.value == FollowOutcome.FOLLOWING) FollowState.FOLLOWING else FollowState.REQUESTED
            edges.value = edges.value + ((viewerUid to targetUid) to state)
        }
        return result
    }

    /** Per-target gate answers; an absent target answers [FollowGate.NONE]. */
    val gates = mutableMapOf<String, AppResult<FollowGate>>()

    /** Set to hold back the gate's answer (a slow connection) until it completes. */
    var gateHold: CompletableDeferred<Unit>? = null

    override suspend fun followGate(targetUid: String): AppResult<FollowGate> {
        calls += "gate:$targetUid"
        gateHold?.await()
        return gates[targetUid] ?: AppResult.Success(FollowGate.NONE)
    }

    override suspend fun unfollow(viewerUid: String, targetUid: String): AppResult<Unit> =
        write("unfollow:$targetUid") { edges.value = edges.value - (viewerUid to targetUid) }

    override suspend fun removeFollower(ownerUid: String, followerUid: String): AppResult<Unit> =
        write("remove:$followerUid") { edges.value = edges.value - (followerUid to ownerUid) }

    override suspend fun approveRequest(ownerUid: String, requesterUid: String): AppResult<Unit> =
        write("approve:$requesterUid") {
            edges.value = edges.value + ((requesterUid to ownerUid) to FollowState.FOLLOWING)
        }

    override suspend fun declineRequest(ownerUid: String, requesterUid: String): AppResult<Unit> =
        write("decline:$requesterUid") {
            val left = requests.value[ownerUid].orEmpty().filter { it.fromUid != requesterUid }
            requests.value = requests.value + (ownerUid to left)
        }

    override fun observeFollowers(ownerUid: String, ownerBand: AgeBand): Flow<List<String>> = edges.map { all ->
        all.filter { (pair, state) -> pair.second == ownerUid && state == FollowState.FOLLOWING }.keys.map { it.first }
    }

    override fun observeFollowing(uid: String): Flow<List<String>> = edges.map { all ->
        all.filter { (pair, state) -> pair.first == uid && state == FollowState.FOLLOWING }.keys.map { it.second }
    }

    override fun observeSentRequests(viewerUid: String): Flow<List<String>> = edges.map { all ->
        all.filter { (pair, state) -> pair.first == viewerUid && state == FollowState.REQUESTED }.keys.map { it.second }
    }

    override fun observeRequests(ownerUid: String, ownerBand: AgeBand): Flow<List<FollowRequest>> =
        requests.map { if (ownerBand == AgeBand.TEEN) it[ownerUid].orEmpty() else emptyList() }

    override fun observeCounts(uid: String): Flow<FollowCounts> = counts.map { it[uid] ?: FollowCounts() }

    private fun write(call: String, onSuccess: () -> Unit): AppResult<Unit> {
        calls += call
        val result = writeResult
        if (result is AppResult.Success) onSuccess()
        return result
    }
}
