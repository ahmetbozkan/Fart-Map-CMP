package com.ahmetbozkan.fartmap.core.domain.moderation

import com.ahmetbozkan.fartmap.core.platform.compatibilityDecompose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The client-only part of the port: where each hit sits in the original text. Parity is BannedTermParityTest. */
class BannedTermMatcherTest {

    private val matcher = BannedTermMatcher(listOf("cunt", "kill yourself", "porn", "kys"), ::compatibilityDecompose)

    private fun String.cut(match: BannedTermMatch) = substring(match.start, match.end)

    @Test
    fun rangeCoversTheWordAsTyped() {
        val text = "total CUUUNT move"
        val hit = matcher.first(text)!!
        assertEquals("cunt", hit.term)
        assertEquals("CUUUNT", text.cut(hit))
    }

    @Test
    fun rangeCoversAWholePhraseAndAccentedLetters() {
        val text = "go k1ll   yoürself now"
        assertEquals("k1ll   yoürself", text.cut(matcher.first(text)!!))
    }

    @Test
    fun rangeCoversASpelledOutWord() {
        val text = "a c.u.n.t ok"
        assertEquals("c.u.n.t", text.cut(matcher.first(text)!!))
    }

    @Test
    fun findAllReturnsEveryHitInOrder() {
        val text = "p0rn and more porn, kys"
        val hits = matcher.findAll(text)
        assertEquals(listOf("p0rn", "porn", "kys"), hits.map { text.cut(it) })
    }

    @Test
    fun ordinaryTextHasNoHits() {
        assertTrue(matcher.findAll("Silent but deadly, kill the lights 💨").isEmpty())
        assertNull(matcher.first(""))
    }

    @Test
    fun emojiAroundAWordKeepTheirPlace() {
        val text = "💨💨 porn 💨"
        assertEquals("porn", text.cut(matcher.first(text)!!))
    }
}
