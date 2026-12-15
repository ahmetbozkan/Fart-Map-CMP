package com.ahmetbozkan.fartmap.core.domain.profile

private const val REGIONAL_INDICATOR_A = 0x1F1E6
private const val CODE_LENGTH = 2

/**
 * The flag emoji for an ISO 3166-1 alpha-2 [code] (two regional indicator symbols), or null for anything that isn't
 * two ASCII letters. A platform without flag glyphs shows the two letters instead, which still reads.
 */
fun flagEmoji(code: String): String? {
    val upper = code.uppercase()
    if (upper.length != CODE_LENGTH || upper.any { it !in 'A'..'Z' }) return null
    return buildString {
        upper.forEach { letter -> appendCodePoint(REGIONAL_INDICATOR_A + (letter - 'A')) }
    }
}

private const val SUPPLEMENTARY_START = 0x10000
private const val HIGH_SURROGATE_START = 0xD800
private const val LOW_SURROGATE_START = 0xDC00
private const val SURROGATE_BITS = 10
private const val LOW_SURROGATE_MASK = 0x3FF

/** Appends a supplementary-plane [codePoint] as its UTF-16 surrogate pair (common code has no `appendCodePoint`). */
private fun StringBuilder.appendCodePoint(codePoint: Int) {
    val offset = codePoint - SUPPLEMENTARY_START
    append(Char(HIGH_SURROGATE_START + (offset shr SURROGATE_BITS)))
    append(Char(LOW_SURROGATE_START + (offset and LOW_SURROGATE_MASK)))
}

private const val STREAK_FEW = 3
private const val STREAK_WEEK = 7
private const val STREAK_TWO_WEEKS = 14
private const val STREAK_MONTH = 30

/** The `length_bucket` of `streak_extended` (Observability.md §11): `2`, `3_6`, `7_13`, `14_29`, `30_plus`. */
fun streakBucket(streak: Int): String = when {
    streak < STREAK_FEW -> "2"
    streak < STREAK_WEEK -> "3_6"
    streak < STREAK_TWO_WEEKS -> "7_13"
    streak < STREAK_MONTH -> "14_29"
    else -> "30_plus"
}
