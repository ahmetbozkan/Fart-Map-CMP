package com.ahmetbozkan.fartmap.firebase.feed

import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.feed.FeedRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.fart.FartPages
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.isSafeDocId
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.FieldPath
import dev.gitlive.firebase.firestore.Query
import kotlin.coroutines.cancellation.CancellationException

/**
 * The Feed's pages (feed decisions 6, 7, 10), newest first, then id, one `get()` each:
 * - Nearby: `farts` PUBLIC, not hidden, not removed, `coarse_location_key in cells`. The rules' PUBLIC list shape; the
 *   existing index `visibility_mode, is_hidden, is_removed, coarse_location_key, timestamp_epoch_ms desc` serves it.
 * - Following: `users/{uid}/friend_farts`, owner-read, server-written; the single-field timestamp index serves it.
 * Logs carry the operation and exception class only: no uid, cell or fart id.
 */
class FirestoreFeedRepository(
    private val firestore: FirestoreProvider,
    logger: Logger,
) : FeedRepository {

    private val nearby = FartPages(logger, FEATURE, operation = "nearby_page", skippedEvent = "feed_fart_skipped")
    private val following = FartPages(logger, FEATURE, operation = "following_page", skippedEvent = "feed_fart_skipped")

    override suspend fun nearbyPage(cells: List<String>, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage> {
        if (cells.isEmpty() || cells.size > FeedRepository.MAX_NEARBY_CELLS) {
            return AppResult.Failure(AppError.ValidationFailed("cells"))
        }
        return page(nearby, "nearby_page_failed", after, limit) {
            firestore.get().collection("farts")
                .where { "visibility_mode" equalTo "PUBLIC" }
                .where { "is_hidden" equalTo false }
                .where { "is_removed" equalTo false }
                .where { "coarse_location_key" inArray cells }
        }
    }

    override suspend fun followingPage(uid: String, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage> {
        if (!isSafeDocId(uid)) return AppResult.Failure(AppError.ValidationFailed("uid"))
        return page(following, "following_page_failed", after, limit) {
            firestore.get().collection("users").document(uid).collection("friend_farts")
        }
    }

    private suspend fun page(
        pages: FartPages,
        failedEvent: String,
        after: OwnFartsCursor?,
        limit: Int,
        base: () -> Query,
    ): AppResult<OwnFartsPage> = try {
        var query = base()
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
        AppResult.Failure(pages.failed(failedEvent, failure))
    }

    private companion object {
        const val FEATURE = "feed"
    }
}
