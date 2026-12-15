package com.ahmetbozkan.fartmap.core.domain.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CountriesTest {
    @Test
    fun aCodeBecomesItsFlag() {
        assertEquals("🇫🇷", flagEmoji("FR"))
        assertEquals("🇹🇷", flagEmoji("tr"))
    }

    @Test
    fun anythingButTwoLettersHasNoFlag() {
        assertNull(flagEmoji(""))
        assertNull(flagEmoji("FRA"))
        assertNull(flagEmoji("1A"))
        assertNull(flagEmoji("É1"))
    }

    @Test
    fun streakLengthsGoToTheirBuckets() {
        assertEquals("2", streakBucket(2))
        assertEquals("3_6", streakBucket(3))
        assertEquals("3_6", streakBucket(6))
        assertEquals("7_13", streakBucket(7))
        assertEquals("14_29", streakBucket(29))
        assertEquals("30_plus", streakBucket(30))
        assertEquals("30_plus", streakBucket(400))
    }
}
