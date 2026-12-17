package com.ahmetbozkan.fartmap.firebase.fart

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsCursor
import com.ahmetbozkan.fartmap.core.domain.fart.OwnFartsPage
import com.ahmetbozkan.fartmap.core.domain.fart.nextCursor
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.map.MapFartDto
import com.ahmetbozkan.fartmap.firebase.map.toDomain
import dev.gitlive.firebase.firestore.DocumentSnapshot
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException

/** Just the sort key of a doc the full mapper couldn't read, so paging can step past it. */
@Serializable
internal data class TimestampOnlyDto(@SerialName("timestamp_epoch_ms") val timestampEpochMs: Long = 0)

/**
 * Turns a newest-first page of public fart docs into an [OwnFartsPage] for the profile lists (own history and someone's
 * farts). A malformed doc is skipped, never fatal, and the cursor comes from the last raw doc, so a skipped one never
 * ends the list early. Logs carry the operation and exception class only: no uid, fart id or content.
 */
internal class FartPages(
    private val logger: Logger,
    private val feature: String,
    private val operation: String,
    private val skippedEvent: String,
) {
    fun toPage(docs: List<DocumentSnapshot>, limit: Int): OwnFartsPage {
        val farts = docs.mapNotNull { it.toFart() }
        val last = docs.lastOrNull()?.let { doc ->
            farts.lastOrNull()?.takeIf { it.id == doc.id }?.let { OwnFartsCursor(it.timestampEpochMs, it.id) }
                ?: OwnFartsCursor(doc.timestampOrZero(), doc.id)
        }
        return OwnFartsPage(farts, nextCursor(returned = docs.size, limit = limit, last = last))
    }

    // The exception class only: SDK messages can carry the query, which holds the uid.
    fun failed(event: String, failure: Throwable): AppError {
        val error = FirestoreWriteErrorMapper.map(failure)
        logger.error(
            feature = feature,
            operation = operation,
            event = event,
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return error
    }

    private fun DocumentSnapshot.timestampOrZero(): Long = try {
        data(TimestampOnlyDto.serializer()).timestampEpochMs
    } catch (failure: SerializationException) {
        skipped(failure)
        0L
    }

    private fun DocumentSnapshot.toFart(): MapFart? = try {
        data(MapFartDto.serializer()).toDomain(id, isPending = metadata.hasPendingWrites)
    } catch (failure: SerializationException) {
        skipped(failure)
    } catch (failure: IllegalArgumentException) {
        skipped(failure)
    }

    private fun skipped(failure: Exception): MapFart? {
        logger.warn(
            feature = feature,
            operation = operation,
            event = skippedEvent,
            error = AppError.ValidationFailed("fart"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return null
    }
}
