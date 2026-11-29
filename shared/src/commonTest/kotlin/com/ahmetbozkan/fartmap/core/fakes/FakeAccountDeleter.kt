package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.session.AccountDeleter
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.CompletableDeferred

/** Records delete requests; [gate] holds a request open (a slow server), [result] is what it returns. */
class FakeAccountDeleter : AccountDeleter {
    var result: AppResult<Unit> = AppResult.Success(Unit)
    var gate: CompletableDeferred<Unit>? = null
    var calls = 0
        private set

    override suspend fun delete(): AppResult<Unit> {
        calls++
        gate?.await()
        return result
    }
}
