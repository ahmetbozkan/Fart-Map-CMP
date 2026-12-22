package com.ahmetbozkan.fartmap.firebase.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ParseRemoteValueTest {
    @Test
    fun aWellFormedValueTakesTheTypeOfTheDefault() {
        assertEquals(5L, parseRemoteValue(" 5 ", 3L))
        assertEquals(false, parseRemoteValue("FALSE", true))
        assertEquals("winter", parseRemoteValue("winter", "default"))
        assertEquals(0.5, parseRemoteValue("0.5", 1.0))
    }

    @Test
    fun aMalformedOrBlankValueIsRejected() {
        assertNull(parseRemoteValue("three", 3L))
        assertNull(parseRemoteValue("yes", true))
        assertNull(parseRemoteValue("  ", "default"))
    }
}
