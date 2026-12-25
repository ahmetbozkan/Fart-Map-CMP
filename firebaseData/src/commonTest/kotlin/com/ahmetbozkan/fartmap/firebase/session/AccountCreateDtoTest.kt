package com.ahmetbozkan.fartmap.firebase.session

import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The shape an account is created with; it must match the `private/account` create rule field by field. */
class AccountCreateDtoTest {
    private fun names(descriptor: SerialDescriptor) =
        (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet()

    @Test
    fun itWritesExactlyTheFieldsTheRuleAsksFor() {
        assertEquals(
            setOf(
                "age_band",
                "linked_providers",
                "is_anonymous",
                "is_suspended",
                "terms_version",
                "terms_accepted_at",
                "created_at",
                "updated_at",
            ),
            names(AccountDto.serializer().descriptor),
        )
    }

    @Test
    fun theTimesAreTheServersAndNothingIsClaimed() {
        val account = AccountDto(ageBand = "AGE_13_17", isAnonymous = true, termsVersion = 2)
        assertEquals(2, account.termsVersion)
        assertEquals(
            listOf(Timestamp.ServerTimestamp, Timestamp.ServerTimestamp, Timestamp.ServerTimestamp),
            listOf(account.termsAcceptedAt, account.createdAt, account.updatedAt),
        )
        assertEquals(emptyList(), account.linkedProviders)
        assertFalse(account.isSuspended)
    }
}
