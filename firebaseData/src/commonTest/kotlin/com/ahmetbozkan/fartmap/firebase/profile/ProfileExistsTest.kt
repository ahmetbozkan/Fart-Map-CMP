package com.ahmetbozkan.fartmap.firebase.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProfileExistsTest {
    @Test
    fun aProfileIsMissingOnlyWhenTheServerConfirmsIt() {
        assertNull(profileExistsFor(exists = false, fromCache = true))
        assertEquals(false, profileExistsFor(exists = false, fromCache = false))
    }

    @Test
    fun aCachedProfileExists() {
        assertEquals(true, profileExistsFor(exists = true, fromCache = true))
        assertEquals(true, profileExistsFor(exists = true, fromCache = false))
    }
}
