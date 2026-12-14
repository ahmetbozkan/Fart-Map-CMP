package com.ahmetbozkan.fartmap.core.domain.moderation

import com.ahmetbozkan.fartmap.core.data.moderation.DefaultBannedTermsRepository
import com.ahmetbozkan.fartmap.core.platform.compatibilityDecompose
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The app's matcher must agree with the server's (`backend/functions/src/lib/bannedTerms.ts`) on every shared vector,
 * and the list bundled with the app must be the backend's list. JVM host only: it reads the repository's files.
 */
class BannedTermParityTest {

    private fun repoFile(path: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, path)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("$path not found above ${System.getProperty("user.dir")}")
    }

    private val vectors: JsonObject by lazy {
        Json.parseToJsonElement(repoFile("backend/moderation/banned-terms-vectors.json").readText()).jsonObject
    }

    private fun strings(element: kotlinx.serialization.json.JsonElement) = element.jsonArray.map {
        it.jsonPrimitive.content
    }

    @Test
    fun agreesWithTheServerOnEverySharedVector() {
        val defaultList = strings(vectors.getValue("defaultList"))
        val cases = vectors.getValue("cases").jsonArray.map { it.jsonObject }
        assertTrue(cases.size >= MIN_CASES, "expected at least $MIN_CASES cases, got ${cases.size}")
        val failures = cases.mapNotNull { case ->
            val text = case.getValue("text").jsonPrimitive.content
            val list = case["list"]?.let(::strings) ?: defaultList
            val expected = case.getValue("expected").takeIf { it != JsonNull }?.jsonPrimitive?.content
            val matcher = BannedTermMatcher(list, ::compatibilityDecompose)
            val actual = matcher.first(text)?.term
            val all = matcher.findAll(text)
            when {
                actual != expected -> "\"$text\": expected $expected, got $actual"
                (expected == null) != all.isEmpty() -> "\"$text\": findAll disagrees with first"
                else -> null
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }

    @Test
    fun normalizesTermsLikeTheServer() {
        val matcher = BannedTermMatcher(emptyList(), ::compatibilityDecompose)
        vectors.getValue("normalizeTerm").jsonArray.map { it.jsonObject }.forEach { case ->
            assertEquals(
                case.getValue("expected").jsonPrimitive.content,
                matcher.normalizeTerm(case.getValue("term").jsonPrimitive.content),
            )
        }
    }

    @Test
    fun bundledListIsTheBackendList() {
        val backend = repoFile("backend/moderation/banned-terms.json").readText()
        val bundled = repoFile("shared/src/commonMain/composeResources/files/moderation/banned-terms.json").readText()
        assertEquals(
            backend,
            bundled,
            "copy backend/moderation/banned-terms.json to composeResources/files/moderation/"
        )
    }

    @Test
    fun bundledListCatchesItsOwnEntriesAndLetsTheVoiceThrough() {
        val terms = DefaultBannedTermsRepository.flattenBannedTerms(
            repoFile("backend/moderation/banned-terms.json").readText()
        )
        val matcher = BannedTermMatcher(terms, ::compatibilityDecompose)
        assertTrue(terms.size > MIN_TERMS)
        assertTrue(matcher.first("k1ll y0urs3lf") != null)
        listOf("That was a shit fart, damn", "my butt exploded lol", "Scunthorpe assassin class", "kill the lights")
            .forEach { assertEquals(null, matcher.first(it), it) }
    }

    private companion object {
        const val MIN_CASES = 80
        const val MIN_TERMS = 150
    }
}
