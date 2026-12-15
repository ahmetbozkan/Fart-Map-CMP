package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.NotificationType
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.Severity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeepLinkInboxTest {
    private val logs = mutableListOf<LogRecord>()
    private val inbox = DeepLinkInbox(Logger(listOf(LogSink { logs += it })))

    @Test
    fun theLatestValidLinkWins() {
        inbox.offerUrl("fartmap://fart/first")
        inbox.offerPush("fartmap://fart/second", "reaction")

        assertEquals(FartLink("second", DeepLinkOrigin.Push(NotificationType.REACTION)), inbox.pending.value)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun aFollowPushGoesToTheSocialSlotAndLeavesTheFartLinkAlone() {
        inbox.offerUrl("fartmap://fart/kept")

        inbox.offerPush("fartmap://user/AbC123", "new_follower")

        assertEquals(SocialLink.User("AbC123", NotificationType.NEW_FOLLOWER), inbox.social.value)
        assertEquals("kept", inbox.pending.value?.fartId)
        inbox.consume(SocialLink.Followers(NotificationType.FOLLOW_REQUEST))
        assertEquals(SocialLink.User("AbC123", NotificationType.NEW_FOLLOWER), inbox.social.value)
        inbox.consume(SocialLink.User("AbC123", NotificationType.NEW_FOLLOWER))
        assertNull(inbox.social.value)
    }

    @Test
    fun aProfileLinkInANonFollowPushIsRejected() {
        inbox.offerPush("fartmap://user/AbC123", "reaction")
        inbox.offerPush("fartmap://followers", null)

        assertNull(inbox.social.value)
        assertEquals(listOf("scheme", "scheme"), logs.map { it.attributes["reason"] })
    }

    @Test
    fun aProfileLinkFromAPlainUrlIsRejected() {
        inbox.offerUrl("fartmap://user/AbC123")

        assertNull(inbox.social.value)
        assertEquals(listOf("scheme"), logs.map { it.attributes["reason"] })
    }

    @Test
    fun anInvalidLinkKeepsThePendingOneAndLogsOnlyAReason() {
        inbox.offerUrl("fartmap://fart/kept")

        inbox.offerUrl("fartmap://fart/secret.id")
        inbox.offerPush("https://evil.example/secretid", "reaction")

        assertEquals("kept", inbox.pending.value?.fartId)
        assertEquals(listOf("id", "scheme"), logs.map { it.attributes["reason"] })
        logs.forEach { record ->
            assertEquals("deep_link_rejected", record.eventName)
            assertEquals(Severity.WARN, record.severity)
            assertEquals("deep_link", record.feature)
            val text = record.toString()
            assertFalse("secret" in text, "the log must hold neither the URL nor the id: $text")
            assertFalse("evil" in text, "the log must hold neither the URL nor the id: $text")
        }
    }

    @Test
    fun consumeClearsOnlyTheSameLink() {
        inbox.offerUrl("fartmap://fart/old")
        val old = inbox.pending.value!!
        inbox.offerUrl("fartmap://fart/new")

        inbox.consume(old)
        assertEquals("new", inbox.pending.value?.fartId)

        inbox.consume(inbox.pending.value!!)
        assertNull(inbox.pending.value)
    }
}
