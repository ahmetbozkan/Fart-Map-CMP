package com.ahmetbozkan.fartmap.firebase.fart

import com.ahmetbozkan.fartmap.core.domain.fart.AuthorFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.authorFartVisibilities
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.isSafeDocId
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.FieldPath
import kotlin.coroutines.cancellation.CancellationException

/**
 * Someone's farts on their profile (other-profiles decisions 3 and 18): `author_user_id == uid`,
 * `visibility_mode in [...]`, not hidden, not removed, newest first, then id. The rules accept PUBLIC for anyone and
 * FOLLOWERS for an approved, unblocked follower (DataContracts §5.2), on the existing index
 * `author_user_id, is_hidden, is_removed, visibility_mode, timestamp_epoch_ms desc`. Public docs only (fuzzed points).
 * Neither uid nor fart id is logged.
 */
class FirestoreAuthorFartsRepository(
    private val firestore: FirestoreProvider,
    logger: Logger,
) : AuthorFartsRepository {

    private val pages = FartPages(
        logger = logger,
        feature = FEATURE,
        operation = OPERATION,
        skippedEvent = "author_fart_skipped",
    )

    override suspend fun page(
        authorUid: String,
        includeFollowers: Boolean,
        after: OwnFartsCursor?,
        limit: Int,
    ): AppResult<OwnFartsPage> {
        if (!isSafeDocId(authorUid)) return AppResult.Failure(AppError.ValidationFailed("author_id"))
        return try {
            var query = firestore.get().collection(COLLECTION)
                .where { "author_user_id" equalTo authorUid }
                .where { "visibility_mode" inArray authorFartVisibilities(includeFollowers) }
                .where { "is_hidden" equalTo false }
                .where { "is_removed" equalTo false }
                .orderBy("timestamp_epoch_ms", Direction.DESCENDING)
                .orderBy(FieldPath.documentId, Direction.DESCENDING)
            if (after != null) query = query.startAfter(after.timestampEpochMs, after.fartId)
            AppResult.Success(pages.toPage(query.limit(limit).get().documents, limit))
        } catch (failure: CancellationException) {
            throw failure
        } catch (
            @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed failure
            failure: Throwable,
        ) {
            AppResult.Failure(pages.failed("author_farts_page_failed", failure))
        }
    }

    private companion object {
        const val COLLECTION = "farts"
        const val FEATURE = "profile"
        const val OPERATION = "author_farts"
    }
}
