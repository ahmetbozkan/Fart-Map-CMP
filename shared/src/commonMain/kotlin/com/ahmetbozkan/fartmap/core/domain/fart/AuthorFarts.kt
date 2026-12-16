package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * The stored visibilities someone's profile list asks for (other-profiles decision 3): PUBLIC always, FOLLOWERS too
 * when the viewer follows the author. PRIVATE never; the rules refuse a query that includes it.
 */
fun authorFartVisibilities(includeFollowers: Boolean): List<String> =
    if (includeFollowers) listOf("PUBLIC", "FOLLOWERS") else listOf("PUBLIC")

/**
 * Someone else's farts for their profile (other-profiles decisions 3 and 18): only what the viewer may read, visible
 * (not hidden, not removed), newest first, paged. Public docs only, so only fuzzed points are seen; rows never show a
 * location.
 */
interface AuthorFartsRepository {
    /**
     * The [limit] farts after [after] (the first page when null), one read (server first, the cache when offline).
     * [includeFollowers] asks for FOLLOWERS farts too and needs an approved follow (else `PermissionDenied`). Never
     * throws.
     */
    suspend fun page(
        authorUid: String,
        includeFollowers: Boolean,
        after: OwnFartsCursor?,
        limit: Int,
    ): AppResult<OwnFartsPage>
}
