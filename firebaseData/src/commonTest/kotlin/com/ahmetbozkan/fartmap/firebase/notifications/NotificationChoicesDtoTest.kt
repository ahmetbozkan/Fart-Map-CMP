package com.ahmetbozkan.fartmap.firebase.notifications

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotificationChoicesDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun choices(raw: String) = json.decodeFromString(NotificationChoicesReadDto.serializer(), raw).toDomain()

    private fun fields(descriptor: SerialDescriptor) =
        (0 until descriptor.elementsCount).map(descriptor::getElementName).toSet()

    /** Must stay inside the `notification_prefs` field set of backend/firestore.rules. */
    @Test
    fun eachSwitchWritesOnlyItsOwnFieldAndTheTimestamp() {
        assertEquals(setOf("reactions", "updated_at"), fields(ReactionsChoiceDto.serializer().descriptor))
        assertEquals(setOf("follows", "updated_at"), fields(FollowsChoiceDto.serializer().descriptor))
    }

    @Test
    fun aSwitchNobodyTouchedIsOn() {
        assertEquals(NotificationChoices(reactions = false, follows = true), choices("""{"reactions": false}"""))
        assertEquals(NotificationChoices(reactions = true, follows = false), choices("""{"follows": false}"""))
        assertEquals(
            NotificationChoices(reactions = false, follows = false),
            choices("""{"reactions": false, "follows": false, "updated_at": {"seconds": 1}}"""),
        )
    }

    @Test
    fun aMissingDocMeansBothOnOnlyWhenTheServerSaysSo() {
        val off = NotificationChoices(reactions = false, follows = false)
        assertEquals(NotificationChoices(), choicesFor(exists = false, fromCache = false) { off })
        assertNull(choicesFor(exists = false, fromCache = true) { off })
        assertEquals(off, choicesFor(exists = true, fromCache = true) { off })
    }
}
