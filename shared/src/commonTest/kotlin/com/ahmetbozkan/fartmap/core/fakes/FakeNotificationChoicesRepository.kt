package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull

/** Set [choices] to null for "not known yet". A successful write shows up in [observe] at once, like the cache. */
class FakeNotificationChoicesRepository : NotificationChoicesRepository {
    val choices = MutableStateFlow<NotificationChoices?>(NotificationChoices())
    val writes = mutableListOf<Triple<String, NotificationKind, Boolean>>()
    var result: AppResult<Unit> = AppResult.Success(Unit)

    override fun observe(uid: String): Flow<NotificationChoices> = choices.filterNotNull()

    override fun setEnabled(uid: String, kind: NotificationKind, enabled: Boolean): AppResult<Unit> {
        writes += Triple(uid, kind, enabled)
        if (result is AppResult.Success) {
            val now = choices.value ?: NotificationChoices()
            choices.value = when (kind) {
                NotificationKind.REACTIONS -> now.copy(reactions = enabled)
                NotificationKind.FOLLOWS -> now.copy(follows = enabled)
            }
        }
        return result
    }
}
