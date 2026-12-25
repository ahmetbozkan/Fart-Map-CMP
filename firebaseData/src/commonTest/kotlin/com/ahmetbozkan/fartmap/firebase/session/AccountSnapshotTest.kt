package com.ahmetbozkan.fartmap.firebase.session

import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/** What the account listeners conclude from one snapshot's existence and metadata. */
class AccountSnapshotTest {
    @Test
    fun aCacheOnlyMissSaysNothingAboutTheAgeBandUntilTheServerConfirmsIt() = runTest {
        val never = { fail("a missing doc is never decoded") }

        val offline = flow { emitAgeBand(exists = false, fromCache = true, never) }.toList()
        val confirmed = flow { emitAgeBand(exists = false, fromCache = false, never) }.toList()

        assertEquals(emptyList(), offline)
        assertEquals(listOf<AgeBand?>(null), confirmed)
    }

    @Test
    fun anExistingDocGivesItsAgeBandEvenFromTheCache() = runTest {
        val bands = flow { emitAgeBand(exists = true, fromCache = true) { AgeBand.TEEN } }.toList()

        assertEquals(listOf<AgeBand?>(AgeBand.TEEN), bands)
    }

    @Test
    fun providersAreJudgedOnlyFromAServerConfirmedDoc() {
        val never = { fail("an unconfirmed doc is never decoded") }

        assertNull(providersStaleFor(exists = false, fromCache = false, hasPendingWrites = false, never))
        assertNull(providersStaleFor(exists = true, fromCache = true, hasPendingWrites = false, never))
        assertNull(providersStaleFor(exists = true, fromCache = false, hasPendingWrites = true, never))
        assertEquals(true, providersStaleFor(exists = true, fromCache = false, hasPendingWrites = false) { true })
        assertEquals(false, providersStaleFor(exists = true, fromCache = false, hasPendingWrites = false) { false })
    }
}
