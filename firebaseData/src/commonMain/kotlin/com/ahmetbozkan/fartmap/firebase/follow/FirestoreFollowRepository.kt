package com.ahmetbozkan.fartmap.firebase.follow

import com.ahmetbozkan.fartmap.core.domain.follow.FOLLOW_LIST_LIMIT
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.follow.FollowGate
import com.ahmetbozkan.fartmap.core.domain.follow.FollowOutcome
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRepository
import com.ahmetbozkan.fartmap.core.domain.follow.FollowRequest
import com.ahmetbozkan.fartmap.core.domain.follow.FollowState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.isSafeDocId
import com.ahmetbozkan.fartmap.firebase.firestore.retryListening
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/** A follow edge as written on create (DataContracts §3.5); the rules check every field. */
@Serializable
internal data class FollowCreateDto(
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    val status: String,
    @SerialName("from_minor") val fromMinor: Boolean,
    @SerialName("requested_at") @Serializable(with = BaseTimestampSerializer::class)
    val requestedAt: BaseTimestamp,
)

/** The read projection of an edge. */
@Serializable
internal data class FollowReadDto(
    @SerialName("from_user_id") val fromUserId: String = "",
    @SerialName("to_user_id") val toUserId: String = "",
    val status: String = "",
    @SerialName("requested_at") @Serializable(with = BaseTimestampSerializer::class)
    val requestedAt: BaseTimestamp? = null,
)

/** A silent decline marker (DataContracts §3.5a), written and read by the target only. */
@Serializable
internal data class FollowDeclineDto(
    @SerialName("from_user_id") val fromUserId: String,
    @SerialName("to_user_id") val toUserId: String,
    @SerialName("declined_at") @Serializable(with = BaseTimestampSerializer::class)
    val declinedAt: BaseTimestamp,
)

/** The counters on a profile doc (server-kept). */
@Serializable
internal data class FollowCountsDto(
    @SerialName("follower_count") val followerCount: Int = 0,
    @SerialName("following_count") val followingCount: Int = 0,
)

/** The read projection of `follow_gates/{uid}` (other-profiles decision 17). */
@Serializable
internal data class FollowGateDto(val mode: String = "")

/** Pure doc shapes and mappings; host-tested. */
internal object FollowDocs {
    const val APPROVED = "APPROVED"
    const val PENDING = "PENDING"

    /** The one id the rules accept for an edge (and its decline marker). */
    fun relId(fromUid: String, toUid: String): String = "${fromUid}_$toUid"

    fun create(fromUid: String, toUid: String, status: String, viewerBand: AgeBand) = FollowCreateDto(
        fromUserId = fromUid,
        toUserId = toUid,
        status = status,
        fromMinor = viewerBand == AgeBand.TEEN,
        requestedAt = Timestamp.ServerTimestamp,
    )

    fun decline(fromUid: String, toUid: String) =
        FollowDeclineDto(fromUserId = fromUid, toUserId = toUid, declinedAt = Timestamp.ServerTimestamp)

    /** An unknown status reads as no follow (fail closed). */
    fun state(edge: FollowReadDto?): FollowState = when (edge?.status) {
        APPROVED -> FollowState.FOLLOWING
        PENDING -> FollowState.REQUESTED
        else -> FollowState.NONE
    }

    /** Pending requests minus declined ones (by requester), newest first; blank ids dropped. */
    fun requests(pending: List<FollowReadDto?>, declinedFrom: Set<String>): List<FollowRequest> = pending
        .filterNotNull()
        .filter { it.status == PENDING && it.fromUserId.isNotBlank() && it.fromUserId !in declinedFrom }
        .map { FollowRequest(it.fromUserId, it.requestedAt.epochMs()) }
        .sortedByDescending { it.requestedAtEpochMs ?: Long.MIN_VALUE }

    /** Only a 13–17 viewer's refused instant follow turns into a request (to another teen; else refused again). */
    fun shouldAskInstead(instantError: AppError?, viewerBand: AgeBand): Boolean =
        instantError == AppError.PermissionDenied && viewerBand == AgeBand.TEEN

    /** An unknown or missing mode reads as no follow (fail closed). */
    fun gate(dto: FollowGateDto?): FollowGate = when (dto?.mode) {
        GATE_OPEN -> FollowGate.OPEN
        GATE_REQUEST -> FollowGate.REQUEST
        else -> FollowGate.NONE
    }

    /** The rules refusing the read is an answer (no button); any other failure is not. */
    fun gateAfter(error: AppError): AppResult<FollowGate> =
        if (error == AppError.PermissionDenied) AppResult.Success(FollowGate.NONE) else AppResult.Failure(error)

    private const val GATE_OPEN = "OPEN"
    private const val GATE_REQUEST = "REQUEST"

    fun counts(dto: FollowCountsDto?): FollowCounts =
        FollowCounts(
            followers = (dto?.followerCount ?: 0).coerceAtLeast(0),
            following = (dto?.followingCount ?: 0).coerceAtLeast(0)
        )

    private fun BaseTimestamp?.epochMs(): Long? =
        (this as? Timestamp)?.let { it.seconds * MILLIS_PER_SECOND + it.nanoseconds / NANOS_PER_MILLI }

    private const val MILLIS_PER_SECOND = 1_000L
    private const val NANOS_PER_MILLI = 1_000_000
}

/**
 * The follow graph on Firestore (DataContracts §3.5, §3.5a). Writes are online-only (LocalData.md §3.6): offline they
 * fail fast with `NetworkUnavailable` and write nothing; online they wait for the server's verdict, bounded by
 * [WRITE_TIMEOUT], because a follow's outcome depends on the target's age band, which only the rules can read. A
 * write that times out may still land later; the live state flows show it then. Logs carry the operation and error
 * category only; never a uid (Security.md §7).
 */
@Suppress("TooManyFunctions") // implements the whole follow-graph contract
class FirestoreFollowRepository(
    private val firestore: FirestoreProvider,
    private val network: NetworkStatus,
    private val logger: Logger,
) : FollowRepository {

    private fun edges() = firestore.get().collection(FOLLOWS)
    private fun edge(fromUid: String, toUid: String) = edges().document(FollowDocs.relId(fromUid, toUid))

    // A query, not a doc get: the rules can't read a missing doc's fields, so a get of a non-follow is refused.
    override fun observeFollowState(viewerUid: String, targetUid: String): Flow<FollowState> = edges()
        .where { "from_user_id" equalTo viewerUid }
        .where { "to_user_id" equalTo targetUid }
        .snapshots
        .map { snapshot -> FollowDocs.state(snapshot.documents.firstOrNull()?.toEdge("observe_state")) }
        .retryListening(onFailure = { logListenFailed("observe_state", it) })

    override suspend fun follow(viewerUid: String, targetUid: String, viewerBand: AgeBand): AppResult<FollowOutcome> {
        // Fail closed on an unknown band: the rules refuse such a requester anyway.
        val invalid = invalidPair(viewerUid, targetUid) ?: AppError.PermissionDenied.takeIf { viewerBand == AgeBand.UNKNOWN }
        if (invalid != null) return AppResult.Failure(invalid)
        val instant = create("follow", viewerUid, targetUid, FollowDocs.APPROVED, viewerBand)
        // A 13–17 viewer whose instant follow was refused may be following another teen: ask instead.
        return if (FollowDocs.shouldAskInstead((instant as? AppResult.Failure)?.error, viewerBand)) {
            val request = create("follow_request", viewerUid, targetUid, FollowDocs.PENDING, viewerBand)
            request.mapTo(FollowOutcome.REQUESTED)
        } else {
            instant.mapTo(FollowOutcome.FOLLOWING)
        }
    }

    private suspend fun create(
        operation: String,
        viewerUid: String,
        targetUid: String,
        status: String,
        viewerBand: AgeBand,
    ): AppResult<Unit> = commit(operation) {
        val dto = FollowDocs.create(viewerUid, targetUid, status, viewerBand)
        edge(viewerUid, targetUid).set(FollowCreateDto.serializer(), dto)
    }

    override suspend fun followGate(targetUid: String): AppResult<FollowGate> {
        if (!isSafeDocId(targetUid)) return AppResult.Failure(AppError.ValidationFailed("target_id"))
        return try {
            val snap = withTimeout(READ_TIMEOUT) { firestore.get().collection(GATES).document(targetUid).get() }
            AppResult.Success(FollowDocs.gate(if (snap.exists) snap.toGate() else null))
        } catch (timeout: TimeoutCancellationException) {
            logReadFailed("follow_gate", AppError.Timeout, timeout)
            AppResult.Failure(AppError.Timeout)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) { // any SDK failure becomes a typed result
            val error = FirestoreWriteErrorMapper.map(failure)
            // A refusal is the expected "no button" answer, not a failure worth a warning.
            if (error != AppError.PermissionDenied) logReadFailed("follow_gate", error, failure)
            FollowDocs.gateAfter(error)
        }
    }

    override suspend fun unfollow(viewerUid: String, targetUid: String): AppResult<Unit> {
        invalidPair(viewerUid, targetUid)?.let { return AppResult.Failure(it) }
        return commit("unfollow") { edge(viewerUid, targetUid).delete() }
    }

    override suspend fun removeFollower(ownerUid: String, followerUid: String): AppResult<Unit> {
        invalidPair(ownerUid, followerUid)?.let { return AppResult.Failure(it) }
        return commit("remove_follower") { edge(followerUid, ownerUid).delete() }
    }

    override suspend fun approveRequest(ownerUid: String, requesterUid: String): AppResult<Unit> {
        invalidPair(ownerUid, requesterUid)?.let { return AppResult.Failure(it) }
        return commit("approve") {
            edge(
                requesterUid,
                ownerUid
            ).update("status" to FollowDocs.APPROVED, "resolved_at" to Timestamp.ServerTimestamp)
        }
    }

    override suspend fun declineRequest(ownerUid: String, requesterUid: String): AppResult<Unit> {
        invalidPair(ownerUid, requesterUid)?.let { return AppResult.Failure(it) }
        val ref = firestore.get().collection(DECLINES).document(FollowDocs.relId(requesterUid, ownerUid))
        return commit("decline") { ref.set(FollowDeclineDto.serializer(), FollowDocs.decline(requesterUid, ownerUid)) }
    }

    override fun observeFollowers(ownerUid: String, ownerBand: AgeBand): Flow<List<String>> {
        var query = edges()
            .where { "to_user_id" equalTo ownerUid }
            .where { "status" equalTo FollowDocs.APPROVED }
        // Anyone not known to be 13–17 lists adults only: the rules refuse the query otherwise (decision 14).
        if (ownerBand != AgeBand.TEEN) query = query.where { "from_minor" equalTo false }
        return query.limit(LIST_LIMIT).snapshots
            .map { snapshot -> snapshot.documents.mapNotNull { it.toEdge("observe_followers")?.fromUserId } }
            .map { uids -> uids.filter(String::isNotBlank) }
            .retryListening(onFailure = { logListenFailed("observe_followers", it) })
    }

    override fun observeFollowing(uid: String): Flow<List<String>> = if (!isSafeDocId(uid)) {
        flowOf(emptyList())
    } else {
        followingOf(uid)
    }

    private fun followingOf(uid: String): Flow<List<String>> = edges()
        .where { "from_user_id" equalTo uid }
        .where { "status" equalTo FollowDocs.APPROVED }
        .limit(LIST_LIMIT)
        .snapshots
        .map { snapshot -> snapshot.documents.mapNotNull { it.toEdge("observe_following")?.toUserId } }
        .map { uids -> uids.filter(String::isNotBlank) }
        .retryListening(onFailure = { logListenFailed("observe_following", it) })

    // The rules let the follower read their own edges, so this query is provable from `from_user_id`.
    override fun observeSentRequests(viewerUid: String): Flow<List<String>> {
        if (!isSafeDocId(viewerUid)) return flowOf(emptyList())
        return edges()
            .where { "from_user_id" equalTo viewerUid }
            .where { "status" equalTo FollowDocs.PENDING }
            .limit(LIST_LIMIT)
            .snapshots
            .map { snapshot -> snapshot.documents.mapNotNull { it.toEdge("observe_sent_requests")?.toUserId } }
            .map { uids -> uids.filter(String::isNotBlank) }
            .retryListening(onFailure = { logListenFailed("observe_sent_requests", it) })
    }

    override fun observeRequests(ownerUid: String, ownerBand: AgeBand): Flow<List<FollowRequest>> {
        // Only a 13–17 user can receive a request; an adult's query would be refused by the rules (decision 14).
        if (ownerBand != AgeBand.TEEN || !isSafeDocId(ownerUid)) return flowOf(emptyList())
        val pending = edges()
            .where { "to_user_id" equalTo ownerUid }
            .where { "status" equalTo FollowDocs.PENDING }
            .limit(LIST_LIMIT)
            .snapshots
            .map { snapshot -> snapshot.documents.map { it.toEdge("observe_requests") } }
        val declined = firestore.get().collection(DECLINES)
            .where { "to_user_id" equalTo ownerUid }
            .snapshots
            .map { snapshot -> snapshot.documents.mapNotNull { it.toEdge("observe_declines")?.fromUserId }.toSet() }
        return combine(pending, declined, FollowDocs::requests)
            .retryListening(onFailure = { logListenFailed("observe_requests", it) })
    }

    override fun observeCounts(uid: String): Flow<FollowCounts> {
        if (!isSafeDocId(uid)) return flowOf(FollowCounts())
        return firestore.get().collection(USERS).document(uid).snapshots
            .map { snap -> FollowDocs.counts(if (snap.exists) snap.toCounts() else null) }
            .retryListening(onFailure = { logListenFailed("observe_counts", it) })
    }

    // One server round trip, bounded; offline nothing is written (no queued write to land later). Every failure becomes
    // a typed result and a structured log.
    private suspend fun commit(operation: String, write: suspend () -> Unit): AppResult<Unit> = try {
        if (!network.isOnline()) {
            logWriteFailed(operation, AppError.NetworkUnavailable, null)
            AppResult.Failure(AppError.NetworkUnavailable)
        } else {
            withTimeout(WRITE_TIMEOUT) { write() }
            AppResult.Success(Unit)
        }
    } catch (timeout: TimeoutCancellationException) {
        logWriteFailed(operation, AppError.Timeout, timeout)
        AppResult.Failure(AppError.Timeout)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (@Suppress("TooGenericExceptionCaught") failure: Exception) { // any SDK failure becomes a typed result
        val error = FirestoreWriteErrorMapper.map(failure)
        logWriteFailed(operation, error, failure)
        AppResult.Failure(error)
    }

    private fun <T> AppResult<Unit>.mapTo(value: T): AppResult<T> = when (this) {
        is AppResult.Success -> AppResult.Success(value)
        is AppResult.Failure -> this
    }

    private fun invalidPair(uid: String, otherUid: String): AppError? = when {
        !isSafeDocId(uid) -> AppError.ValidationFailed("uid")
        !isSafeDocId(otherUid) || otherUid == uid -> AppError.ValidationFailed("target_id")
        else -> null
    }

    // A malformed doc is skipped, never fatal. No ids are logged.
    private fun DocumentSnapshot.toEdge(operation: String): FollowReadDto? = try {
        data(FollowReadDto.serializer())
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "follow_doc_skipped",
            error = AppError.ValidationFailed("follow"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        null
    }

    private fun DocumentSnapshot.toGate(): FollowGateDto? = try {
        data(FollowGateDto.serializer())
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = "follow_gate",
            event = "follow_gate_skipped",
            error = AppError.ValidationFailed("follow_gate"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        null
    }

    private fun DocumentSnapshot.toCounts(): FollowCountsDto? = try {
        data(FollowCountsDto.serializer())
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = "observe_counts",
            event = "follow_counts_skipped",
            error = AppError.ValidationFailed("profile"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        null
    }

    private fun logWriteFailed(operation: String, error: AppError, failure: Throwable?) {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "follow_write_failed",
            error = error,
            attributes = mapOf("exception" to (failure?.let { it::class.simpleName } ?: "none")),
        )
    }

    private fun logReadFailed(operation: String, error: AppError, failure: Throwable) {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "follow_read_failed",
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }

    // The exception itself isn't logged: its message could name the edge (two uids).
    private fun logListenFailed(operation: String, failure: Throwable) {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "follow_listen_failed",
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }

    private companion object {
        const val FEATURE = "follow"
        const val FOLLOWS = "follow_relationships"
        const val DECLINES = "follow_declines"
        const val GATES = "follow_gates"
        const val USERS = "users"
        const val LIST_LIMIT = FOLLOW_LIST_LIMIT
        val WRITE_TIMEOUT = 15.seconds
        val READ_TIMEOUT = 10.seconds
    }
}
