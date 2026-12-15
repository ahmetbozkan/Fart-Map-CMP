package com.ahmetbozkan.fartmap.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals

/** Follow pushes in the foreground (follow-graph decision 5): the `follows` channels, the server's tag, Followers links. */
class ForegroundFollowPushTest {
    private val title = "New follower 👀"
    private val body = "Gassy Bob is now following you. Keep it smelly."

    private fun dropped(reason: String) = ForegroundPushDecision.Drop(reason)

    @Test
    fun `a follow push is shown on the follows channels with its server tag and a canonical link`() {
        val decide = { data: Map<String, String>, channel: String?, tag: String? ->
            ForegroundPushPayload.decide(title, body, data, channel, tag)
        }
        val follower = mapOf("notification_type" to "new_follower", "link" to " fartmap://user/Abc123/ ")
        val shown = ForegroundPushDecision.Show(
            tag = "followers",
            title = title,
            body = body,
            extras = mapOf("notification_type" to "new_follower", "link" to "fartmap://user/Abc123"),
            follow = true,
        )

        assertEquals(shown, decide(follower, "follows", "followers"))
        assertEquals(shown.copy(quiet = true), decide(follower, "follows_quiet", "followers"))
        // An odd tag falls back to one per type.
        assertEquals(shown.copy(tag = "follow:new_follower"), decide(follower, "follows", "bad tag/../x"))
        // A request opens Followers.
        val requestData = mapOf("notification_type" to "follow_request", "link" to "fartmap://followers")
        val request = decide(requestData, "follows", "a1b2")
        assertEquals("fartmap://followers", (request as ForegroundPushDecision.Show).extras["link"])
        // A follow link with a non-follow type, or without text, is dropped.
        val wrongType = mapOf("notification_type" to "reaction", "link" to "fartmap://user/Abc123")
        assertEquals(dropped(ForegroundPushPayload.REASON_TYPE), decide(wrongType, "follows", null))
        val accepted = mapOf("notification_type" to "follow_accepted", "link" to "fartmap://user/Abc123")
        assertEquals(
            dropped(ForegroundPushPayload.REASON_CONTENT),
            ForegroundPushPayload.decide(null, body, accepted),
        )
    }
}
