package com.ahmetbozkan.fartmap.core.domain.follow

import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/** The viewer's follow of someone (follow-graph decisions 1–3). A silently declined request still reads REQUESTED. */
enum class FollowState { NONE, REQUESTED, FOLLOWING }

/** How a follow went: instant (an 18+ target) or a request awaiting the target's approval (teen to teen). */
enum class FollowOutcome { FOLLOWING, REQUESTED }

/**
 * What the viewer may do on someone's profile (other-profiles decisions 2, 7, 17), from the rules-gated
 * `follow_gates/{uid}`: [OPEN] = instant follow (an 18+ target), [REQUEST] = ask (a teen viewing a teen), [NONE] = no
 * Follow button and no farts list. NONE covers an adult viewing a teen, a block either way, and a missing gate,
 * without saying which (fail closed).
 */
enum class FollowGate { OPEN, REQUEST, NONE }

/** Server-kept counts (decision 8). [followers] includes anonymous teen fans an adult never sees listed (decision 14). */
data class FollowCounts(val followers: Int = 0, val following: Int = 0)

/** The most uids a follow list or request inbox returns (the repository's query limit). */
const val FOLLOW_LIST_LIMIT = 500

/** A pending request in the target's inbox (decision 3); declined ones are left out. */
data class FollowRequest(val fromUid: String, val requestedAtEpochMs: Long?)

/**
 * The follow graph (ADR-0034, DataContracts §3.5). Writes wait for the server's verdict (bounded by a timeout): a
 * follow can't be queued offline because only the server knows whether the target takes instant follows. Reads are
 * live and never throw; a failed listener is logged and retried.
 */
@Suppress("TooManyFunctions") // one contract for the follow graph: its writes, lists and the profile gate
interface FollowRepository {
    /** The viewer's follow of [targetUid], live. */
    fun observeFollowState(viewerUid: String, targetUid: String): Flow<FollowState>

    /**
     * Follows [targetUid]: instant for an 18+ target; for a 13–17 viewer, a request when the target is 13–17 too.
     * Refused (`AppError.PermissionDenied`) for an adult following a teen, across a block, or with no known age band.
     */
    suspend fun follow(viewerUid: String, targetUid: String, viewerBand: AgeBand): AppResult<FollowOutcome>

    /**
     * What the viewer may do on [targetUid]'s profile; one read, bounded. A refusal by the rules is [FollowGate.NONE];
     * only a failure to get any answer (offline with nothing cached, a timeout) is an `AppResult.Failure`.
     */
    suspend fun followGate(targetUid: String): AppResult<FollowGate>

    /** Unfollows, or cancels a pending request. Silent. */
    suspend fun unfollow(viewerUid: String, targetUid: String): AppResult<Unit>

    /** Removes [followerUid] from the owner's followers. Silent. Never an anonymous teen fan of an adult (decision 14). */
    suspend fun removeFollower(ownerUid: String, followerUid: String): AppResult<Unit>

    /** Approves a pending request to the owner (teen to teen). */
    suspend fun approveRequest(ownerUid: String, requesterUid: String): AppResult<Unit>

    /** Declines silently: the requester keeps seeing "Requested"; the server clears it after 7 days (decision 3). */
    suspend fun declineRequest(ownerUid: String, requesterUid: String): AppResult<Unit>

    /** The owner's active followers' uids. An adult owner never gets 13–17 followers (decision 14). */
    fun observeFollowers(ownerUid: String, ownerBand: AgeBand): Flow<List<String>>

    /** The uids [uid] actively follows: the owner's own list, or someone's opened list (ADR-0012). */
    fun observeFollowing(uid: String): Flow<List<String>>

    /**
     * The uids [viewerUid] asked to follow and that haven't answered (teen to teen), for "Requested" rows on the
     * viewer's own Following list. A silently declined request stays here until the server clears it (decision 3).
     */
    fun observeSentRequests(viewerUid: String): Flow<List<String>>

    /** Pending requests to the owner, newest first, minus declined ones. Empty unless [ownerBand] is TEEN. */
    fun observeRequests(ownerUid: String, ownerBand: AgeBand): Flow<List<FollowRequest>>

    /** The follower and following counts on [uid]'s profile. */
    fun observeCounts(uid: String): Flow<FollowCounts>
}
