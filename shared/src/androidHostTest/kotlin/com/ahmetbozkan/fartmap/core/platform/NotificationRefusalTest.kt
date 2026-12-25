package com.ahmetbozkan.fartmap.core.platform

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NotificationRefusalTest {
    @Test
    fun onlyARefusalWithoutAPromptLeadsToTheSettings() {
        assertTrue(wasRefusedSilently(answer = false, rationaleBefore = false, rationaleAfter = false))
        assertFalse(wasRefusedSilently(answer = false, rationaleBefore = false, rationaleAfter = true), "first no")
        assertFalse(wasRefusedSilently(answer = false, rationaleBefore = true, rationaleAfter = false), "second no")
        assertFalse(wasRefusedSilently(answer = true, rationaleBefore = false, rationaleAfter = false))
    }

    @Test
    fun aPromptLostToARotationOpensNothing() {
        assertFalse(wasRefusedSilently(answer = null, rationaleBefore = false, rationaleAfter = false))
    }
}
