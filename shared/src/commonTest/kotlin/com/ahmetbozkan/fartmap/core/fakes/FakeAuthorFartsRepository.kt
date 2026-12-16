package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.fart.AuthorFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.observability.AppResult

/** Answers each page from [results] by its cursor (null = the first page); records every request in [requests]. */
class FakeAuthorFartsRepository : AuthorFartsRepository {
    data class Request(val authorUid: String, val includeFollowers: Boolean, val after: OwnFartsCursor?, val limit: Int)

    val requests = mutableListOf<Request>()
    val results = mutableMapOf<OwnFartsCursor?, AppResult<OwnFartsPage>>()

    override suspend fun page(
        authorUid: String,
        includeFollowers: Boolean,
        after: OwnFartsCursor?,
        limit: Int,
    ): AppResult<OwnFartsPage> {
        requests += Request(authorUid, includeFollowers, after, limit)
        return results[after] ?: AppResult.Success(OwnFartsPage(emptyList(), next = null))
    }
}
