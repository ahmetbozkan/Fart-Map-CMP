package com.ahmetbozkan.fartmap.core.domain.session

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * The "sign-out wipe not yet confirmed" mark (`local_reset_pending`, LocalData.md §5/§7). Device-scoped: it outlives the
 * sign-out it belongs to. [SignOut] sets it before ending the session and clears it after a successful wipe;
 * [RetryPendingLocalReset] finishes the wipe at the auth entry while it is set.
 */
interface LocalResetMarker {
    /** A storage error is logged and reads as true: an extra reset while signed out is harmless. */
    val pending: Flow<Boolean>

    suspend fun setPending(pending: Boolean): AppResult<Unit>
}
