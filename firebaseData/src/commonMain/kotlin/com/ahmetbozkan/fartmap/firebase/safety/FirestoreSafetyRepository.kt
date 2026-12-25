package com.ahmetbozkan.fartmap.firebase.safety

import com.ahmetbozkan.fartmap.core.domain.safety.BlockList
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/** A report as written (DataContracts §3.12). Only the moderation path reads it back; the reporter never can. */
@Serializable
internal data class ReportDto(
    @SerialName("report_id") val reportId: String,
    @SerialName("reporter_user_id") val reporterUserId: String,
    @SerialName("target_type") val targetType: String,
    @SerialName("target_id") val targetId: String,
    @SerialName("reason_code") val reasonCode: String,
    val status: String,
    @SerialName("created_at") @Serializable(with = BaseTimestampSerializer::class)
    val createdAt: BaseTimestamp,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

/** A block as written (DataContracts §3.6). */
@Serializable
internal data class BlockDto(
    @SerialName("blocker_id") val blockerId: String,
    @SerialName("blocked_id") val blockedId: String,
    @SerialName("created_at") @Serializable(with = BaseTimestampSerializer::class)
    val createdAt: BaseTimestamp,
)

/** The read projection of a block: only who is blocked. */
@Serializable
internal data class BlockReadDto(@SerialName("blocked_id") val blockedId: String = "")

/** The blocked-people list's projection. [createdAt] is null while the server hasn't confirmed the block yet. */
@Serializable
internal data class BlockRowReadDto(
    @SerialName("blocked_id") val blockedId: String = "",
    @SerialName("created_at") @Serializable(with = BaseTimestampSerializer::class)
    val createdAt: BaseTimestamp? = null,
)

internal object SafetyDocs {
    const val TARGET_FART = "FART"
    const val TARGET_USER = "USER"
    const val STATUS_OPEN = "OPEN"

    /** One report per reporter per target (the rules require exactly this id). */
    fun reportId(uid: String, targetType: String, targetId: String): String = "${uid}_${targetType}_$targetId"

    /** One block per pair, directional (the rules require exactly this id). */
    fun blockId(uid: String, blockedUid: String): String = "${uid}_$blockedUid"

    fun report(uid: String, targetType: String, targetId: String, reason: ReportReason): ReportDto = ReportDto(
        reportId = reportId(uid, targetType, targetId),
        reporterUserId = uid,
        targetType = targetType,
        targetId = targetId,
        reasonCode = reason.wireName,
        status = STATUS_OPEN,
        createdAt = Timestamp.ServerTimestamp,
        updatedAt = Timestamp.ServerTimestamp,
    )

    fun block(uid: String, blockedUid: String): BlockDto =
        BlockDto(blockerId = uid, blockedId = blockedUid, createdAt = Timestamp.ServerTimestamp)

    /** The blocked uids of the caller's block docs; blank ids (malformed docs) are dropped. */
    fun blockedUids(docs: List<BlockReadDto?>): Set<String> =
        docs.mapNotNull { it?.blockedId?.takeIf(String::isNotBlank) }.toSet()

    /** The blocked uids, newest block first; unconfirmed blocks are the newest. Ties by uid, so rows never jump. */
    fun newestFirst(docs: List<BlockRowReadDto?>): List<String> = docs.filterNotNull()
        .filter { it.blockedId.isNotBlank() }
        .sortedWith(
            compareByDescending<BlockRowReadDto> { (it.createdAt as? Timestamp)?.seconds ?: Long.MAX_VALUE }
                .thenByDescending { (it.createdAt as? Timestamp)?.nanoseconds ?: 0 }
                .thenBy { it.blockedId },
        )
        .map { it.blockedId }
        .distinct()
}

/**
 * Report, block and unblock through the single write path (LocalData.md §3): one batch per action launched in
 * [AppWriteScope], never awaited, so all three work offline. A refused write (a repeated report) is logged by the write scope with its op
 * name only; no report id, reporter or target is ever logged here (Security.md §7).
 */
class FirestoreSafetyRepository(
    private val firestore: FirestoreProvider,
    private val writes: AppWriteScope,
    private val logger: Logger,
) : SafetyRepository {

    override fun reportFart(uid: String, fartId: String, reason: ReportReason): AppResult<Unit> {
        invalid(uid, fartId)?.let { return AppResult.Failure(it) }
        return report(SafetyDocs.report(uid, SafetyDocs.TARGET_FART, fartId, reason))
    }

    override fun reportUser(uid: String, targetUid: String, reason: ReportReason): AppResult<Unit> {
        invalidPair(uid, targetUid, selfKey = "target_id")?.let { return AppResult.Failure(it) }
        return report(SafetyDocs.report(uid, SafetyDocs.TARGET_USER, targetUid, reason))
    }

    private fun report(dto: ReportDto): AppResult<Unit> {
        val db = firestore.get()
        val ref = db.collection(REPORTS).document(dto.reportId)
        writes.launchWrite(op = "safety.report") {
            db.batch().set(ref, ReportDto.serializer(), dto).commit()
        }
        return AppResult.Success(Unit)
    }

    override fun blockUser(uid: String, blockedUid: String): AppResult<Unit> {
        invalidPair(uid, blockedUid)?.let { return AppResult.Failure(it) }
        val db = firestore.get()
        val ref = blockRef(uid, blockedUid)
        writes.launchWrite(op = "safety.block") {
            db.batch().set(ref, BlockDto.serializer(), SafetyDocs.block(uid, blockedUid)).commit()
        }
        return AppResult.Success(Unit)
    }

    override fun unblockUser(uid: String, blockedUid: String): AppResult<Unit> {
        invalidPair(uid, blockedUid)?.let { return AppResult.Failure(it) }
        val db = firestore.get()
        val ref = blockRef(uid, blockedUid)
        writes.launchWrite(op = "safety.unblock") { db.batch().delete(ref).commit() }
        return AppResult.Success(Unit)
    }

    // Block and unblock address the same doc: the id the rules require.
    private fun blockRef(uid: String, blockedUid: String) =
        firestore.get().collection(BLOCKS).document(SafetyDocs.blockId(uid, blockedUid))

    // Nobody blocks or reports themselves; [selfKey] names the field in the typed error.
    private fun invalidPair(uid: String, otherUid: String, selfKey: String = "blocked_id"): AppError? =
        invalid(uid, otherUid) ?: AppError.ValidationFailed(selfKey).takeIf { uid == otherUid }

    override fun observeBlockedUids(uid: String): Flow<Set<String>> =
        blocksOf(uid).snapshots
            .map { snapshot -> snapshot.documents.map { it.readBlock(BlockReadDto.serializer()) } }
            .map(SafetyDocs::blockedUids)
            .endOnFailure()

    // With metadata changes: the server confirming what the cache had (also "nobody") changes only the metadata.
    override fun observeBlockList(uid: String): Flow<BlockList> =
        blocksOf(uid).snapshots(includeMetadataChanges = true)
            .map { snapshot ->
                val rows = snapshot.documents.map { it.readBlock(BlockRowReadDto.serializer()) }
                BlockList(uids = SafetyDocs.newestFirst(rows), fromCache = snapshot.metadata.isFromCache)
            }
            .distinctUntilChanged()
            .endOnFailure()

    private fun blocksOf(uid: String) = firestore.get().collection(BLOCKS).where { "blocker_id" equalTo uid }

    /**
     * Ends the flow (the [SafetyRepository] contract): the map keeps the last set it saw, the blocked-people list shows
     * an error. The exception itself isn't passed on: its message could name the caller's block docs (blocker and
     * blocked uids).
     */
    private fun <T> Flow<T>.endOnFailure(): Flow<T> = catch { failure ->
        if (failure is CancellationException) throw failure
        logger.error(
            feature = FEATURE,
            operation = "observe_blocks",
            event = "blocks_listen_failed",
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }

    private fun invalid(uid: String, otherId: String): AppError? = when {
        uid.isBlank() -> AppError.ValidationFailed("uid")
        otherId.isBlank() -> AppError.ValidationFailed("target_id")
        else -> null
    }

    // A malformed doc is skipped (it hides no one), never fatal. No ids are logged.
    private fun <T> DocumentSnapshot.readBlock(serializer: KSerializer<T>): T? = try {
        data(serializer)
    } catch (failure: SerializationException) {
        logger.warn(
            feature = FEATURE,
            operation = "observe_blocks",
            event = "block_doc_skipped",
            error = AppError.ValidationFailed("block"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        null
    }

    private companion object {
        const val FEATURE = "safety"
        const val REPORTS = "moderation_reports"
        const val BLOCKS = "blocks"
    }
}
