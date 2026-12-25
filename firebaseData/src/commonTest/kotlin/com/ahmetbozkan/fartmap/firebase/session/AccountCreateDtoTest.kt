package com.ahmetbozkan.fartmap.firebase.session

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The two shapes an account is created with; they must match the `private/account` create rule. */
class AccountCreateDtoTest {
    private val required =
        setOf("age_band", "linked_providers", "is_anonymous", "is_suspended", "created_at", "updated_at")

    private fun names(descriptor: SerialDescriptor) =
        (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet()

    @Test
    fun withoutAnAcceptanceNoTermsFieldIsWritten() {
        assertEquals(required, names(AccountDto.serializer().descriptor))
    }

    @Test
    fun anAcceptanceAddsExactlyItsVersionAndTime() {
        assertEquals(
            required + setOf("terms_version", "terms_accepted_at"),
            names(AcceptedAccountDto.serializer().descriptor),
        )
    }

    @Test
    fun theTimesAreTheServersAndTheRestMatchesAPlainAccount() {
        val plain = AccountDto(ageBand = "AGE_13_17", isAnonymous = true)
        val accepted = AcceptedAccountDto(ageBand = "AGE_13_17", isAnonymous = true, termsVersion = 2)
        assertEquals(2, accepted.termsVersion)
        assertEquals(
            listOf(Timestamp.ServerTimestamp, Timestamp.ServerTimestamp, Timestamp.ServerTimestamp),
            listOf(accepted.termsAcceptedAt, accepted.createdAt, accepted.updatedAt),
        )
        assertEquals(plain.ageBand, accepted.ageBand)
        assertEquals(plain.linkedProviders, accepted.linkedProviders)
        assertEquals(plain.isAnonymous, accepted.isAnonymous)
        assertFalse(accepted.isSuspended)
    }
}
