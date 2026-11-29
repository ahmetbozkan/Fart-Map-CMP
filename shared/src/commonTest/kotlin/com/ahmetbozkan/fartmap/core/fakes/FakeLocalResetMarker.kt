package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.session.LocalResetMarker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** In-memory `local_reset_pending`. [setFails] makes setting the mark fail; [clearFails] makes clearing it fail. */
class FakeLocalResetMarker(var value: Boolean = false) : LocalResetMarker {
    var setFails = false
    var clearFails = false

    override val pending: Flow<Boolean> = flow { emit(value) }

    override suspend fun setPending(pending: Boolean): AppResult<Unit> {
        if (if (pending) setFails else clearFails) return AppResult.Failure(AppError.Unknown)
        value = pending
        return AppResult.Success(Unit)
    }
}
