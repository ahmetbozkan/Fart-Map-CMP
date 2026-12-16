package com.ahmetbozkan.fartmap.core.domain.fart

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** other-profiles decision 3: a non-follower asks for PUBLIC only; a follower adds FOLLOWERS; PRIVATE never. */
class AuthorFartsTest {
    @Test
    fun visibilitiesFollowTheFollow() {
        assertEquals(listOf("PUBLIC"), authorFartVisibilities(includeFollowers = false))
        assertEquals(listOf("PUBLIC", "FOLLOWERS"), authorFartVisibilities(includeFollowers = true))
        assertFalse("PRIVATE" in authorFartVisibilities(true) + authorFartVisibilities(false))
    }
}
