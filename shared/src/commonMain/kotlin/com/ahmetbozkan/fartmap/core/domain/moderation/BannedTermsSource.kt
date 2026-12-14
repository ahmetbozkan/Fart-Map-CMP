package com.ahmetbozkan.fartmap.core.domain.moderation

import com.ahmetbozkan.fartmap.core.observability.AppResult

/**
 * The server's banned-term list (`app_config/banned_terms`, DataContracts.md §3.17b; log-fart decision 18): flattened,
 * normalized terms, editable without a release. One read per call; a failure is logged and typed, and
 * [BannedTermsRepository] falls back to the copy bundled with the app.
 */
interface BannedTermsSource {
    suspend fun loadTerms(): AppResult<List<String>>
}

/** The story field's as-you-type check (log-fart decision 10): a matcher over the best list available. Never throws. */
interface BannedTermsRepository {
    suspend fun matcher(): BannedTermMatcher
}
