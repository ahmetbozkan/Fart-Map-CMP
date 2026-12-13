package com.ahmetbozkan.fartmap.core.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class ForegroundPushPayloadTest {

    private val title = "Toxic! ☣️"
    private val body = "Someone rated your fart a biohazard."
    private val id = "seed_fart_001"

    private fun data(
        link: String? = "fartmap://fart/$id",
        type: String? = "reaction",
        fartId: String? = id,
    ): Map<String, String> = buildMap {
        link?.let { put("link", it) }
        type?.let { put("notification_type", it) }
        fartId?.let { put("fart_id", it) }
    }

    private fun shown(fartId: String) = ForegroundPushDecision.Show(
        tag = fartId,
        title = title,
        body = body,
        extras = mapOf(
            "notification_type" to "reaction",
            "fart_id" to fartId,
            "link" to "fartmap://fart/$fartId",
        ),
    )

    private fun decide(data: Map<String, String>) = ForegroundPushPayload.decide(title, body, data)

    private fun dropped(reason: String) = ForegroundPushDecision.Drop(reason)

    /** Quiet only on the quiet channel: fart-detail decision 13's "+N more" update. */
    @Test
    fun `a reaction push is shown tagged by fart id with the tap extras, quietly only on the quiet channel`() {
        assertEquals(shown(id), decide(data()))
        fun on(channel: String?) = ForegroundPushPayload.decide(title, body, data(), channelId = channel)
        assertEquals(shown(id).copy(quiet = true), on("reactions_quiet"))
        listOf("reactions", null, "other").forEach { assertEquals(shown(id), on(it), "channel=$it") }
    }

    @Test
    fun `an auto id is shown`() {
        val auto = "AbCdEfGhIj0123456789"

        assertEquals(shown(auto), decide(data(link = "fartmap://fart/$auto", fartId = auto)))
    }

    @Test
    fun `the fart_id key is optional`() {
        assertEquals(shown(id), decide(data(fartId = null)))
    }

    @Test
    fun `the link is normalised`() {
        assertEquals(shown("x1"), decide(data(link = " FARTMAP://fart/x1/ ", fartId = "x1")))
    }

    @Test
    fun `unknown data keys never reach the extras`() {
        assertEquals(shown(id), decide(data() + ("extra" to "value")))
    }

    @Test
    fun `a missing or malformed link is dropped`() {
        listOf(null, "https://fart/$id", "fartmap://fart/..", "fartmap://fart/a/b").forEach { link ->
            assertEquals(dropped(ForegroundPushPayload.REASON_LINK), decide(data(link = link)), "link=$link")
        }
    }

    @Test
    fun `only reaction pushes are shown`() {
        listOf("other", null).forEach { type ->
            assertEquals(dropped(ForegroundPushPayload.REASON_TYPE), decide(data(type = type)), "type=$type")
        }
    }

    @Test
    fun `a fart_id that disagrees with the link is dropped`() {
        assertEquals(dropped(ForegroundPushPayload.REASON_FART_ID), decide(data(fartId = "another")))
    }

    @Test
    fun `a drop reason never carries the payload`() {
        val reasons = listOf(
            decide(data(link = "fartmap://fart/a/b")),
            decide(data(type = id)),
            decide(data(fartId = "another")),
            ForegroundPushPayload.decide(null, body, data()),
        ).map { (it as ForegroundPushDecision.Drop).reason }

        assertEquals(listOf("link", "type", "fart_id", "content"), reasons)
    }

    @Test
    fun `a push without title or body is dropped`() {
        listOf(null to body, title to " ", null to null).forEach { (t, b) ->
            assertEquals(
                dropped(ForegroundPushPayload.REASON_CONTENT),
                ForegroundPushPayload.decide(t, b, data()),
                "title=$t body=$b",
            )
        }
    }
}
