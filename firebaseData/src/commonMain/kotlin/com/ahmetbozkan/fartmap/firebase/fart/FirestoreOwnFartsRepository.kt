package com.ahmetbozkan.fartmap.firebase.fart

import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsUpdate
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlin.coroutines.cancellation.CancellationException

/**
 * The Profile history query (my-profile decision 20): `author_user_id == uid && is_removed == false`, newest event
 * first, then id, a shape the rules allow for the author (DataContracts §5.2) on the composite index
 * `author_user_id + is_removed + timestamp_epoch_ms desc` (`firestore.indexes.json`). Public docs only (ADR-0019).
 * Neither the uid nor a fart id is logged.
 */
class FirestoreOwnFartsRepository(
    private val firestore: FirestoreProvider,
    logger: Logger,
) : OwnFartsRepository {

    private val pages = FartPages(logger, feature = FEATURE, operation = OPERATION, skippedEvent = "own_fart_skipped")

    override fun observeRecent(uid: String, limit: Int): Flow<OwnFartsUpdate> =
        ownFarts(uid).limit(limit).snapshots(includeMetadataChanges = true)
            .map<_, OwnFartsUpdate> { snapshot ->
                OwnFartsUpdate.Loaded(pages.toPage(snapshot.documents, limit), snapshot.metadata.isFromCache)
            }
            .catch { failure ->
                if (failure is CancellationException) throw failure
                emit(OwnFartsUpdate.Failed(pages.failed("own_farts_listen_failed", failure)))
            }

    override suspend fun pageAfter(uid: String, after: OwnFartsCursor, limit: Int): AppResult<OwnFartsPage> = try {
        val snapshot = ownFarts(uid).startAfter(after.timestampEpochMs, after.fartId).limit(limit).get()
        AppResult.Success(pages.toPage(snapshot.documents, limit))
    } catch (failure: CancellationException) {
        throw failure
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed failure
        failure: Throwable,
    ) {
        AppResult.Failure(pages.failed("own_farts_page_failed", failure))
    }

    private fun ownFarts(uid: String): Query = firestore.get().collection(COLLECTION)
        .where { "author_user_id" equalTo uid }
        .where { "is_removed" equalTo false }
        .orderBy("timestamp_epoch_ms", Direction.DESCENDING)
        .orderBy(FieldPath.documentId, Direction.DESCENDING)

    private companion object {
        const val COLLECTION = "farts"
        const val FEATURE = "profile"
        const val OPERATION = "own_farts"
    }
}
