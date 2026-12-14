package com.ahmetbozkan.fartmap.core.domain.moderation

/**
 * One banned list entry found in a text: the normalized [term] and where it sits in the original text
 * ([start] inclusive, [end] exclusive, UTF-16 indices), for the story field's error underline. Never log [term] next
 * to the user's text (Security.md §7).
 */
data class BannedTermMatch(val term: String, val start: Int, val end: Int)

/**
 * The app's port of the server matcher `backend/functions/src/lib/bannedTerms.ts` (log-fart decisions 10, 18): whole
 * words and phrases, case-insensitive, catching accents, leetspeak, stretched letters, zero-width characters, a
 * trailing plural and spelled-out words, never substrings ("Scunthorpe" is fine). Both sides run the shared vectors
 * in `backend/moderation/banned-terms-vectors.json`; change them together.
 *
 * [decompose] is Unicode NFKD (the platform's normalizer; the domain can't import it). Unlike the server, the text is
 * folded one code point at a time so every token keeps its place in the original text; the only differences are
 * case rules that depend on context (Greek final sigma) and letters outside the Basic Multilingual Plane, which count
 * as separators here. The client check is UX only: the server re-checks every story (decision 19).
 */
class BannedTermMatcher(terms: List<String>, private val decompose: (String) -> String) {

    private class Candidate(val keys: List<String>, val term: String)

    private class Token(val text: String, val start: Int, val end: Int)

    private val byFirstWord: Map<String, List<Candidate>> = buildMap<String, MutableList<Candidate>> {
        for (entry in terms) {
            val term = normalizeTerm(entry)
            if (term.isEmpty()) continue
            val keys = term.split(" ").map(::keyOf)
            getOrPut(keys.first()) { mutableListOf() }.add(Candidate(keys, term))
        }
    }

    val isEmpty: Boolean get() = byFirstWord.isEmpty()

    /** The stored form of a list entry: folded, every other non-alphanumeric run a single space, trimmed. */
    fun normalizeTerm(term: String): String {
        val folded = foldCodePoint(term)
        val out = StringBuilder()
        var pendingSpace = false
        for (char in folded) {
            if (char.isWordChar()) {
                if (pendingSpace && out.isNotEmpty()) out.append(' ')
                pendingSpace = false
                out.append(char)
            } else {
                pendingSpace = true
            }
        }
        return out.toString()
    }

    /** The first entry found, exactly as the server's `findBannedTerm` picks it (parity-tested), or null. */
    @Suppress("ReturnCount") // mirrors `findBannedTerm` step by step, so a parity diff stays readable
    fun first(text: String): BannedTermMatch? {
        if (isEmpty) return null
        val tokens = tokensOf(text)
        val forms = tokens.map { token -> variantsOf(token.text).mapTo(LinkedHashSet(), ::keyOf) }
        for (start in forms.indices) {
            val hit = candidateAt(forms, start)
            if (hit != null) return match(tokens, start, start + hit.keys.size, hit.term)
        }
        return spelledOut(tokens).firstOrNull()
    }

    /** Every entry found, without overlaps, for underlining. Non-empty exactly when [first] is non-null. */
    fun findAll(text: String): List<BannedTermMatch> {
        if (isEmpty) return emptyList()
        val tokens = tokensOf(text)
        val forms = tokens.map { token -> variantsOf(token.text).mapTo(LinkedHashSet(), ::keyOf) }
        val found = mutableListOf<BannedTermMatch>()
        var start = 0
        while (start < forms.size) {
            val hit = candidateAt(forms, start)
            if (hit == null) {
                start++
            } else {
                found += match(tokens, start, start + hit.keys.size, hit.term)
                start += hit.keys.size
            }
        }
        val direct = found.toList()
        spelledOut(tokens).filterTo(found) { hit -> direct.none { it.start < hit.end && hit.start < it.end } }
        return found.sortedBy { it.start }
    }

    /** The first list entry whose words start at token [start], in the server's search order. */
    private fun candidateAt(forms: List<Set<String>>, start: Int): Candidate? {
        for (form in forms[start]) {
            for (candidate in byFirstWord[form].orEmpty()) {
                val keys = candidate.keys
                if (start + keys.size > forms.size) continue
                if ((1 until keys.size).all { offset -> keys[offset] in forms[start + offset] }) return candidate
            }
        }
        return null
    }

    private fun match(tokens: List<Token>, from: Int, to: Int, term: String) =
        BannedTermMatch(term = term, start = tokens[from].start, end = tokens[to - 1].end)

    /**
     * "n.i.g.g.e.r" / "k y s": three or more single letters in a row, joined, as one word. Every window of the run is
     * tried, because a real one-letter word may sit in front ("a c.u.n.t"). Runs are capped to bound the work. One hit
     * per run, in order.
     */
    private fun spelledOut(tokens: List<Token>): List<BannedTermMatch> {
        val hits = mutableListOf<BannedTermMatch>()
        var run = mutableListOf<Token>()
        for (token in tokens + null) {
            if (token != null && token.text.length == 1 && run.size < MAX_RUN) {
                run.add(token)
                continue
            }
            checkRun(run)?.let(hits::add)
            run = if (token != null && token.text.length == 1) mutableListOf(token) else mutableListOf()
        }
        return hits
    }

    @Suppress("NestedBlockDepth") // mirrors the TS spelled-out loop
    private fun checkRun(run: List<Token>): BannedTermMatch? {
        for (from in 0..run.size - MIN_SPELLED) {
            for (to in from + MIN_SPELLED..run.size) {
                val joined = run.subList(from, to).joinToString("") { it.text }
                for (form in variantsOf(joined)) {
                    val hit = byFirstWord[keyOf(form)].orEmpty().firstOrNull { it.keys.size == 1 }
                    if (hit != null) return BannedTermMatch(hit.term, run[from].start, run[to - 1].end)
                }
            }
        }
        return null
    }

    /** Raw tokens with their place in [text]: split at everything except letters, digits and the leet symbols. */
    @Suppress("NestedBlockDepth") // one pass over code points, keeping offsets for the underline
    private fun tokensOf(text: String): List<Token> {
        val tokens = mutableListOf<Token>()
        val current = StringBuilder()
        var tokenStart = -1
        var tokenEnd = -1
        var index = 0
        while (index < text.length) {
            val width = if (text[index].isHighSurrogate() && index + 1 < text.length &&
                text[index + 1].isLowSurrogate()
            ) {
                2
            } else {
                1
            }
            val folded = foldCodePoint(text.substring(index, index + width))
            for (char in folded) {
                if (char.isWordChar() || char in LEET_SYMBOLS) {
                    if (current.isEmpty()) tokenStart = index
                    current.append(char)
                    tokenEnd = index + width
                } else if (current.isNotEmpty()) {
                    tokens += Token(current.toString(), tokenStart, tokenEnd)
                    current.clear()
                }
            }
            index += width
        }
        if (current.isNotEmpty()) tokens += Token(current.toString(), tokenStart, tokenEnd)
        return tokens
    }

    /** Lowercase, accents stripped, zero-width and apostrophes removed (so "i'll" is "ill"); see `fold()` in TS. */
    private fun foldCodePoint(text: String): String = decompose(text)
        .filterNot { it.category in MARKS || it in ZERO_WIDTH || it in APOSTROPHES }
        .replace('ı', 'i')
        .lowercase()

    /** The forms one raw token may stand for; every form is lowercase letters/digits only. */
    @Suppress("NestedBlockDepth") // mirrors `variants()` in bannedTerms.ts
    private fun variantsOf(raw: String): Set<String> {
        val bases = linkedSetOf(raw, raw.trimStart('!', '@', '$').trimEnd('!', '$'))
        val forms = LinkedHashSet<String>()
        for (base in bases) {
            if (base.isEmpty()) continue
            for (one in ONE_AS) {
                val mapped = base.map { char -> if (char == '1') one else LEET[char] ?: char }
                    .filter { it.isWordChar() }
                    .joinToString("")
                for (form in listOf(mapped, collapse(mapped, 1), collapse(mapped, 2))) {
                    forms.add(form)
                    if (form.length > PLURAL_MIN && form.endsWith("s")) forms.add(form.dropLast(1))
                    if (form.length > PLURAL_ES_MIN && form.endsWith("es")) forms.add(form.dropLast(2))
                }
            }
        }
        forms.remove("")
        return forms
    }

    private companion object {
        const val MAX_RUN = 24
        const val MIN_SPELLED = 3
        const val PLURAL_MIN = 3
        const val PLURAL_ES_MIN = 4
        const val KEY_MIN = 3
        const val STRETCH_MIN = 3
        val ONE_AS = listOf('i', 'l')
        val LEET = mapOf('0' to 'o', '3' to 'e', '4' to 'a', '5' to 's', '7' to 't', '@' to 'a', '$' to 's', '!' to 'i')
        val LEET_SYMBOLS = setOf('@', '$', '!')
        val ZERO_WIDTH = setOf('​', '‌', '‍', '⁠', '﻿', '­')
        val APOSTROPHES = setOf('\'', '’', '‘', '`', '´')
        val MARKS = setOf(
            CharCategory.NON_SPACING_MARK,
            CharCategory.ENCLOSING_MARK,
            CharCategory.COMBINING_SPACING_MARK
        )
        val NUMBERS = setOf(CharCategory.DECIMAL_DIGIT_NUMBER, CharCategory.LETTER_NUMBER, CharCategory.OTHER_NUMBER)

        /** `\p{L}\p{N}` of the TS matcher. */
        fun Char.isWordChar(): Boolean = isLetter() || category in NUMBERS

        /** Runs of [STRETCH_MIN] or more equal characters shrink to [keep] of them. */
        fun collapse(value: String, keep: Int): String = collapseRuns(value, STRETCH_MIN, keep)

        /**
         * The comparison key of a word: runs of 2+ equal letters collapse to one ("kill" and "kil" meet), but only
         * when that leaves at least three letters; shorter words ("xxx", "wop") compare exactly.
         */
        fun keyOf(word: String): String {
            val collapsed = collapseRuns(word, 2, 1)
            return if (collapsed.length >= KEY_MIN) collapsed else word
        }

        fun collapseRuns(value: String, minRun: Int, keep: Int): String {
            val out = StringBuilder()
            var index = 0
            while (index < value.length) {
                var end = index
                while (end < value.length && value[end] == value[index]) end++
                val run = end - index
                repeat(if (run >= minRun) keep else run) { out.append(value[index]) }
                index = end
            }
            return out.toString()
        }
    }
}
