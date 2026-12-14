package com.ahmetbozkan.fartmap.firebase.fart

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.nextCursor
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.map.MapFartDto
import com.ahmetbozkan.fartmap.firebase.map.toDomain
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/** Just the sort key of a doc the full mapper couldn't read, so paging can step past it. */
@Serializable
internal data class TimestampOnlyDto(@SerialName("timestamp_epoch_ms") val timestampEpochMs: Long = 0)

/**
 * The Profile history query (my-profile decision 20): `author_user_id == uid && is_removed == false`, newest event
 * first, then id, a shape the rules allow for the author (DataContracts §5.2) on the composite index
 * `author_user_id + is_removed + timestamp_epoch_ms desc` (`firestore.indexes.json`). Public docs only (ADR-0019).
 * Neither the uid nor a fart id is logged.
 */
class FirestoreOwnFartsRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : OwnFartsRepository {

    override fun observeRecent(uid: String, limit: Int): Flow<OwnFartsUpdate> =
        ownFarts(uid).limit(limit).snapshots(includeMetadataChanges = true)
            .map<_, OwnFartsUpdate> { snapshot ->
                OwnFartsUpdate.Loaded(snapshot.documents.toPage(limit), snapshot.metadata.isFromCache)
            }
            .catch { failure ->
                if (failure is CancellationException) throw failure
                emit(OwnFartsUpdate.Failed(failed("own_farts_listen_failed", failure)))
            }

    override suspend fun pageAfter(uid: String, after: OwnFartsCursor, limit: Int): AppResult<OwnFartsPage> = try {
        val snapshot = ownFarts(uid).startAfter(after.timestampEpochMs, after.fartId).limit(limit).get()
        AppResult.Success(snapshot.documents.toPage(limit))
    } catch (failure: CancellationException) {
        throw failure
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed failure
        failure: Throwable,
    ) {
        AppResult.Failure(failed("own_farts_page_failed", failure))
    }

    private fun ownFarts(uid: String): Query = firestore.get().collection(COLLECTION)
        .where { "author_user_id" equalTo uid }
        .where { "is_removed" equalTo false }
        .orderBy("timestamp_epoch_ms", Direction.DESCENDING)
        .orderBy(FieldPath.documentId, Direction.DESCENDING)

    // The cursor comes from the last raw document, so a skipped one never ends the history early.
    private fun List<DocumentSnapshot>.toPage(limit: Int): OwnFartsPage {
        val farts = mapNotNull { it.toOwnFart() }
        val last = lastOrNull()?.let { doc ->
            farts.lastOrNull()?.takeIf { it.id == doc.id }?.let { OwnFartsCursor(it.timestampEpochMs, it.id) }
                ?: OwnFartsCursor(doc.timestampOrZero(), doc.id)
        }
        return OwnFartsPage(farts, nextCursor(returned = size, limit = limit, last = last))
    }

    private fun DocumentSnapshot.timestampOrZero(): Long = try {
        data(TimestampOnlyDto.serializer()).timestampEpochMs
    } catch (failure: SerializationException) {
        skipped(failure)
        0L
    }

    // A malformed document is skipped, not fatal: one bad doc must not blank the history. No content is logged.
    private fun DocumentSnapshot.toOwnFart(): MapFart? = try {
        data(MapFartDto.serializer()).toDomain(id, isPending = metadata.hasPendingWrites)
    } catch (failure: SerializationException) {
        skipped(failure)
    } catch (failure: IllegalArgumentException) {
        skipped(failure)
    }

    private fun skipped(failure: Exception): MapFart? {
        logger.warn(
            feature = FEATURE,
            operation = OPERATION,
            event = "own_fart_skipped",
            error = AppError.ValidationFailed("fart"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return null
    }

    // The exception class only: SDK messages can carry the query, which holds the uid.
    private fun failed(event: String, failure: Throwable): AppError {
        val error = FirestoreWriteErrorMapper.map(failure)
        logger.error(
            feature = FEATURE,
            operation = OPERATION,
            event = event,
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return error
    }

    private companion object {
        const val COLLECTION = "farts"
        const val FEATURE = "profile"
        const val OPERATION = "own_farts"
    }
}
