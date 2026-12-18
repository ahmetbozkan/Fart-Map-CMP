package com.ahmetbozkan.fartmap.core.domain.feed

import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.observability.AppResult

/** The Feed's two lists (feed decision 1). [wireName] is the stored and the analytics value. */
enum class FeedSegment(val wireName: String) {
    NEARBY("nearby"),
    FOLLOWING("following"),
    ;

    companion object {
        /** Null for a missing or unknown value: the caller picks the first-open default (feed decision 2). */
        fun fromWire(raw: String?): FeedSegment? = entries.firstOrNull { it.wireName == raw }
    }
}

/**
 * The Feed's paged reads (feed decisions 6, 7, 10), newest first, then id, one read per page (server first, the cache
 * when offline). Public docs and the server's copies only, so only fuzzed points are seen. Never throws.
 */
interface FeedRepository {
    /**
     * PUBLIC, not hidden, not removed farts in [cells] (geohash-6, 1..[MAX_NEARBY_CELLS]); the caller's own public farts
     * are included. PUBLIC is adults-only by the rules, so no minor's fart can come back.
     */
    suspend fun nearbyPage(cells: List<String>, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage>

    /**
     * The caller's `users/[uid]/friend_farts` copies: the PUBLIC and FOLLOWERS farts of people they follow, written by
     * the server only. The copies carry no reaction counts (DataContracts §3.5b); the caller reads the live farts.
     */
    suspend fun followingPage(uid: String, after: OwnFartsCursor?, limit: Int): AppResult<OwnFartsPage>

    companion object {
        /**
         * Firestore counts an `in` as one disjunction per value: cells × 4 equality filters + 2 sort orders must stay
         * within 100. The widened block (21 cells, 86) fits; 25 cells would not.
         */
        const val MAX_NEARBY_CELLS = 24
    }
}
