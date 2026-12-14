package com.ahmetbozkan.fartmap.firebase.moderation

import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsSource
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.coroutines.cancellation.CancellationException

/** `app_config/banned_terms` as the seed script writes it (DataContracts.md §3.17b); `updated_at` isn't read. */
@Serializable
internal data class BannedTermsDto(
    @SerialName("version") val version: Int = 0,
    @SerialName("terms") val terms: List<String> = emptyList(),
)

/**
 * One read of the server list (signed-in read, server-only write). A missing doc reads as an empty list (the caller
 * then uses the bundled copy). Failures are logged with the exception class only, never the list.
 */
class FirestoreBannedTermsSource(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : BannedTermsSource {

    override suspend fun loadTerms(): AppResult<List<String>> = try {
        val snapshot = firestore.get().document(PATH).get()
        val terms = if (snapshot.exists) snapshot.data(BannedTermsDto.serializer()).terms else emptyList()
        AppResult.Success(terms.filter { it.isNotBlank() })
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK and decoding exceptions; logged and typed
        failure: Throwable,
    ) {
        val error = FirestoreWriteErrorMapper.map(failure)
        logger.warn(
            feature = FEATURE,
            operation = "load_terms",
            event = "banned_terms_load_failed",
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        AppResult.Failure(error)
    }

    private companion object {
        const val PATH = "app_config/banned_terms"
        const val FEATURE = "moderation"
    }
}
