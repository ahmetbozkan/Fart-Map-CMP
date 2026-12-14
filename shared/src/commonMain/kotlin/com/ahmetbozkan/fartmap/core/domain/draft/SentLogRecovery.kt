package com.ahmetbozkan.fartmap.core.domain.draft

/**
 * The last log handed to the write path, as the shell sees it (`log-fart/screens/logged-confirmation.md` decision 5):
 * when the server later refuses that fart, its fields become the log sheet's draft again. The Log Fart feature
 * implements it, so the shell never imports the feature.
 */
interface SentLogRecovery {
    /**
     * Turns the kept copy of [fartId] back into the draft and drops the copy. False when there is no copy for that
     * fart (a later log replaced it) or a newer draft already exists, which is never overwritten. Never throws.
     */
    suspend fun restore(fartId: String): Boolean
}
