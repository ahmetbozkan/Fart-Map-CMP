package com.ahmetbozkan.fartmap.core.domain.fart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OwnFartsTest {
    private val last = OwnFartsCursor(10, "a")

    @Test
    fun aFullPageContinuesAfterItsLastDocument() {
        assertEquals(last, nextCursor(returned = 2, limit = 2, last = last))
    }

    @Test
    fun aShortPageIsTheLast() {
        assertNull(nextCursor(returned = 1, limit = 2, last = last))
        assertNull(nextCursor(returned = 0, limit = 2, last = null))
    }
}
