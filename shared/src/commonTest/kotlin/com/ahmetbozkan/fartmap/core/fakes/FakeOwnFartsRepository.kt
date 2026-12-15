package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsRepository
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsUpdate
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription

/** [recent] drives the live first page; [pages] answers `pageAfter` by cursor (missing = an empty last page). */
class FakeOwnFartsRepository : OwnFartsRepository {
    val recent = MutableSharedFlow<OwnFartsUpdate>(replay = 1)
    val pages = mutableMapOf<OwnFartsCursor, AppResult<OwnFartsPage>>()
    val requested = mutableListOf<OwnFartsCursor>()

    /** One entry (the uid) per subscription to the live first page. */
    val observed = mutableListOf<String>()

    override fun observeRecent(uid: String, limit: Int): Flow<OwnFartsUpdate> = recent.onSubscription { observed += uid }

    override suspend fun pageAfter(uid: String, after: OwnFartsCursor, limit: Int): AppResult<OwnFartsPage> {
        requested += after
        return pages[after] ?: AppResult.Success(OwnFartsPage(emptyList(), next = null))
    }
}
