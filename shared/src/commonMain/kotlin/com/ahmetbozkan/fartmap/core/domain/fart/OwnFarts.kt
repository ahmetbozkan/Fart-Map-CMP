package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * Where the next page of the user's own farts starts: just after this fart in the newest-first order (event time,
 * then id, so two farts at the same instant are neither skipped nor repeated).
 */
data class OwnFartsCursor(val timestampEpochMs: Long, val fartId: String)

/** One page of own farts, newest first; [next] is null when this was the last page. */
data class OwnFartsPage(val farts: List<MapFart>, val next: OwnFartsCursor?)

/** One step of the live first page. [Failed] ends the flow; subscribe again to retry. */
sealed interface OwnFartsUpdate {
    data class Loaded(val page: OwnFartsPage, val isFromCache: Boolean) : OwnFartsUpdate

    data class Failed(val error: AppError) : OwnFartsUpdate
}

/**
 * The user's own farts for the Profile history (my-profile decisions 10, 20): every visibility, moderation-hidden ones
 * included (flagged by [MapFart.isHidden]), deleted ones never. Public docs only, so only fuzzed points are seen.
 */
interface OwnFartsRepository {
    /** The newest [limit] farts, live (a fart logged offline shows at once as pending). Never throws. */
    fun observeRecent(uid: String, limit: Int): Flow<OwnFartsUpdate>

    /** The [limit] farts after [after], one read (server first, the cache when offline). Never throws. */
    suspend fun pageAfter(uid: String, after: OwnFartsCursor, limit: Int): AppResult<OwnFartsPage>
}

/**
 * The cursor after a page: [last] is the last document the query returned (even one skipped as malformed, so a bad
 * doc never ends the history early), [returned] how many it returned; null when fewer than [limit] came back.
 */
fun nextCursor(returned: Int, limit: Int, last: OwnFartsCursor?): OwnFartsCursor? =
    if (returned < limit) null else last
