package com.ahmetbozkan.fartmap.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ContactHandoffTest {
    @Test
    fun aMailAddressEscapesWhatWouldBreakIt() {
        val draft = EmailDraft("help@example.com", "Fart Map & co", "Line 1\nTür 100% ?=+")

        assertEquals(
            "mailto:help@example.com?subject=Fart%20Map%20%26%20co&body=Line%201%0D%0AT%C3%BCr%20100%25%20%3F%3D%2B",
            draft.toMailtoUri(),
        )
    }

    @Test
    fun aSupportContactIsAnEmailAddress() {
        assertFailsWith<IllegalArgumentException> { SupportContact("https://example.com") }
    }
}
