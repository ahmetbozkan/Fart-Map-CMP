package com.ahmetbozkan.fartmap.core.domain.notifications

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/** The pushes a user can switch off, each on its own (settings-safety decision 1). */
enum class NotificationKind {
    /** Someone reacted to their fart. */
    REACTIONS,

    /** New followers, follow requests and accepted requests. */
    FOLLOWS,
}

/** Which pushes the account wants (DataContracts §3.1.4). Both are on until the owner says otherwise. */
data class NotificationChoices(val reactions: Boolean = true, val follows: Boolean = true) {
    fun isOn(kind: NotificationKind): Boolean = when (kind) {
        NotificationKind.REACTIONS -> reactions
        NotificationKind.FOLLOWS -> follows
    }
}

/** The write op of [NotificationChoicesRepository.setEnabled], for `PendingWriteMonitor.rejections`. */
const val NOTIFICATION_CHOICE_WRITE_OP = "notifications.choice"

/** `users/{uid}/private/notification_prefs`: owner-only, follows the account to a new phone. The server enforces it. */
interface NotificationChoicesRepository {
    /**
     * The account's choices, live, with this device's own changes at once. Emits nothing until they are known: a doc
     * missing only from the local cache is not "both on". Never fails; a broken listener is logged and retried.
     */
    fun observe(uid: String): Flow<NotificationChoices>

    /**
     * Switches one [kind] and leaves the other as it is, so two devices don't undo each other. Launched in
     * AppWriteScope (op [NOTIFICATION_CHOICE_WRITE_OP]); works offline. A blank uid is a `ValidationFailed`.
     */
    fun setEnabled(uid: String, kind: NotificationKind, enabled: Boolean): AppResult<Unit>
}
