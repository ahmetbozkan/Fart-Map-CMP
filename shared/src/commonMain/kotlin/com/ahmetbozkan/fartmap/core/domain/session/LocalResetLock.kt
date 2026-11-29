package com.ahmetbozkan.fartmap.core.domain.session

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One cache wipe at a time. [SignOut] wipes right after the session ends, which already shows the auth entry; a quick
 * sign-in tap there runs [RetryPendingLocalReset]. Without this lock the two `terminate()` / `clearPersistence()` runs
 * could overlap, and the retry could clear the mark while the first wipe is still going. One instance per process
 * (a Koin single).
 */
class LocalResetLock {
    private val mutex = Mutex()

    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
