package com.ahmetbozkan.fartmap.core.data.moderation

import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatcher
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsSource
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.compatibilityDecompose
import com.ahmetbozkan.fartmap.resources.Res
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.IOException
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.MissingResourceException

/**
 * [BannedTermsRepository]: the server list from [source], else the copy
 * bundled with the app (`files/moderation/banned-terms.json`, kept equal to `backend/moderation/banned-terms.json` by a
 * host test), compiled once per process. A list that can't be read at all gives an empty matcher (logged): the check
 * is UX only and the server re-checks every story.
 */
@OptIn(ExperimentalResourceApi::class)
class DefaultBannedTermsRepository(
    private val source: BannedTermsSource,
    private val logger: Logger,
    private val readBundled: suspend () -> ByteArray = { Res.readBytes(BUNDLED_PATH) },
    private val decompose: (String) -> String = ::compatibilityDecompose,
) : BannedTermsRepository {
    private val mutex = Mutex()
    private var cached: BannedTermMatcher? = null

    override suspend fun matcher(): BannedTermMatcher = mutex.withLock {
        cached ?: BannedTermMatcher(loadTerms(), decompose).also { cached = it }
    }

    private suspend fun loadTerms(): List<String> =
        when (val remote = source.loadTerms()) {
            is AppResult.Success -> remote.value.ifEmpty { bundledTerms() }
            // The source logged the failure; the bundled copy covers it.
            is AppResult.Failure -> bundledTerms()
        }

    private suspend fun bundledTerms(): List<String> = try {
        flattenBannedTerms(readBundled().decodeToString())
    } catch (missing: MissingResourceException) {
        bundledFailed(missing)
    } catch (failure: IOException) {
        bundledFailed(failure)
    } catch (malformed: SerializationException) {
        bundledFailed(malformed)
    } catch (malformed: IllegalArgumentException) {
        bundledFailed(malformed)
    }

    // The class name only: a parser message can quote part of the list.
    private fun bundledFailed(failure: Exception): List<String> {
        logger.warn(
            feature = FEATURE,
            operation = "bundled_terms",
            event = "banned_terms_bundled_failed",
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return emptyList()
    }

    companion object {
        const val BUNDLED_PATH = "files/moderation/banned-terms.json"
        private const val FEATURE = "moderation"

        /** The category arrays of the list file, in the server's order (`bannedTermsList.ts`). */
        private val CATEGORIES = listOf("slurs", "sexual", "threats")

        /**
         * The categorized file as raw terms (the matcher normalizes them). Throws [IllegalArgumentException] or
         * [SerializationException] on a malformed file.
         */
        fun flattenBannedTerms(json: String): List<String> {
            val root = Json.parseToJsonElement(json).jsonObject
            return CATEGORIES.flatMap { category -> stringsOf(root, category) }
        }

        private fun stringsOf(root: JsonObject, category: String): List<String> {
            val entries = root[category] as? JsonArray ?: throw IllegalArgumentException("banned-terms: $category")
            return entries.map { entry ->
                val primitive = entry as? JsonPrimitive
                require(primitive != null && primitive.isString) { "banned-terms: $category" }
                primitive.content
            }
        }
    }
}
