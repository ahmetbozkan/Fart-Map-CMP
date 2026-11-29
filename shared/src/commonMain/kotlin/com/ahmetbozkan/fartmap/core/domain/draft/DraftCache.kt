package com.ahmetbozkan.fartmap.core.domain.draft

import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * The saved Log Fart draft as other features see it: only "throw it away" (Settings, STORY-01-07-01). The Log Fart
 * feature's own repository extends this, so features never import each other.
 */
interface DraftCache {
    /** Removes the saved draft, if any. A failed write is logged by the implementation and returned typed. */
    suspend fun clear(): AppResult<Unit>
}
