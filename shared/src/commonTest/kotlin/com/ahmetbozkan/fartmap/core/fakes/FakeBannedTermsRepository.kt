package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatcher
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository

/** A fixed term list; decomposition is the identity (the matcher's own tests cover NFKD). */
class FakeBannedTermsRepository(terms: List<String> = emptyList()) : BannedTermsRepository {
    private val matcher = BannedTermMatcher(terms) { it }

    override suspend fun matcher(): BannedTermMatcher = matcher
}
