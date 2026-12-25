package com.ahmetbozkan.fartmap.firebase.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.NOTIFICATION_CHOICE_WRITE_OP
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.retryListening
import dev.gitlive.firebase.firestore.BaseTimestamp
import dev.gitlive.firebase.firestore.BaseTimestampSerializer
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The choices as read (DataContracts §3.1.4). A field nobody has switched yet is absent, which means on. */
@Serializable
internal data class NotificationChoicesReadDto(val reactions: Boolean = true, val follows: Boolean = true) {
    fun toDomain() = NotificationChoices(reactions = reactions, follows = follows)
}

/** One switch as written, merged into the doc: only its own field and the timestamp. */
@Serializable
internal data class ReactionsChoiceDto(
    val reactions: Boolean,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

/** See [ReactionsChoiceDto]. */
@Serializable
internal data class FollowsChoiceDto(
    val follows: Boolean,
    @SerialName("updated_at") @Serializable(with = BaseTimestampSerializer::class)
    val updatedAt: BaseTimestamp,
)

/** One snapshot's choices: both on when the server confirms there is no doc, null for a miss from the cache only. */
internal fun choicesFor(exists: Boolean, fromCache: Boolean, decode: () -> NotificationChoices): NotificationChoices? =
    when {
        exists -> decode()
        fromCache -> null
        else -> NotificationChoices()
    }

class FirestoreNotificationChoicesRepository(
    private val firestore: FirestoreProvider,
    private val writes: AppWriteScope,
    private val logger: Logger,
) : NotificationChoicesRepository {

    // With metadata changes: when the server confirms that a doc missing from the cache doesn't exist, only the
    // metadata changes, and without them the switches of someone who never touched one would stay unknown.
    override fun observe(uid: String): Flow<NotificationChoices> = doc(uid).snapshots(includeMetadataChanges = true)
        .mapNotNull { snap ->
            choicesFor(snap.exists, snap.metadata.isFromCache) {
                snap.data(NotificationChoicesReadDto.serializer()).toDomain()
            }
        }
        .retryListening(onFailure = ::logListenFailed)
        .distinctUntilChanged()

    override fun setEnabled(uid: String, kind: NotificationKind, enabled: Boolean): AppResult<Unit> {
        if (uid.isBlank()) return AppResult.Failure(AppError.ValidationFailed("uid"))
        val doc = doc(uid)
        val now = Timestamp.ServerTimestamp
        writes.launchWrite(op = NOTIFICATION_CHOICE_WRITE_OP) {
            when (kind) {
                NotificationKind.REACTIONS ->
                    doc.set(ReactionsChoiceDto.serializer(), ReactionsChoiceDto(enabled, now), merge = true)
                NotificationKind.FOLLOWS ->
                    doc.set(FollowsChoiceDto.serializer(), FollowsChoiceDto(enabled, now), merge = true)
            }
        }
        return AppResult.Success(Unit)
    }

    private fun doc(uid: String) = firestore.get().document("users/$uid/private/notification_prefs")

    // The exception class only: its message can carry the doc path, which holds the uid.
    private fun logListenFailed(failure: Throwable) {
        logger.error(
            feature = "notifications",
            operation = "observe_notification_choices",
            event = "notification_choices_listen_failed",
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
    }
}
