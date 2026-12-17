package com.ahmetbozkan.fartmap.firebase.profile

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.observability.Severity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** STORY-01-07-02 acceptance 7: reading someone's public name, and the listener's retry and redacted log. */
@OptIn(ExperimentalCoroutinesApi::class)
class PublicProfileReadTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val records = mutableListOf<LogRecord>()
    private val logger = Logger(sinks = listOf(LogSink { records += it }), nowMillis = { 0 })

    private fun read(raw: String) = json.decodeFromString(PublicProfileReadDto.serializer(), raw).toDomain()

    @Test
    fun aProfileDocMapsToItsName() {
        val raw = """{"user_id":"u9","display_name":"Zesty Tuba 12","avatar_id":"avatar_free_bean","follower_count":3}"""
        assertEquals(PublicProfile("Zesty Tuba 12", avatarId = "avatar_free_bean"), read(raw))
    }

    /** STORY-01-07-05 acceptance 6: a missing or blank avatar id is null, never guessed. */
    @Test
    fun aMissingOrBlankAvatarIsNull() {
        assertEquals(PublicProfile("Zesty Tuba 12"), read("""{"display_name":"Zesty Tuba 12"}"""))
        assertEquals(PublicProfile("Zesty Tuba 12"), read("""{"display_name":"Zesty Tuba 12","avatar_id":"  "}"""))
    }

    /** fart-detail decision 15: the server-only supporter flag; absent is false. */
    @Test
    fun theSupporterFlagMapsAndDefaultsToFalse() {
        assertEquals(
            PublicProfile("Zesty Tuba 12", isSupporter = true),
            read("""{"display_name":"Zesty Tuba 12","is_supporter":true}"""),
        )
        assertEquals(
            PublicProfile("Zesty Tuba 12", isSupporter = false),
            read("""{"display_name":"Zesty Tuba 12","is_supporter":false}"""),
        )
        assertFalse(read("""{"display_name":"Zesty Tuba 12"}""")!!.isSupporter)
    }

    /** ADR-0012, other-profiles decision 10: "Show who I follow" maps; absent is private. */
    @Test
    fun theFollowingListFlagMapsAndDefaultsToPrivate() {
        assertEquals(
            PublicProfile("Zesty Tuba 12", followingListPublic = true),
            read("""{"display_name":"Zesty Tuba 12","is_following_list_public":true}"""),
        )
        assertFalse(read("""{"display_name":"Zesty Tuba 12"}""")!!.followingListPublic)
    }

    @Test
    fun aBlankOrMissingNameReadsAsNoProfile() {
        assertNull(read("""{"display_name":"   "}"""))
        assertNull(read("""{"avatar_id":"avatar_free_bean"}"""))
    }

    /** Each collection runs the next script: values, then an optional failure. */
    private fun scripted(vararg runs: Pair<List<PublicProfile?>, Throwable?>): Flow<PublicProfile?> {
        var run = 0
        return flow {
            val (values, failure) = runs[run++]
            values.forEach { emit(it) }
            if (failure != null) throw failure
        }
    }

    @Test
    fun aFailureIsLoggedAndRetriedAndTheFlowCarriesOn() = runTest {
        val source = scripted(
            listOf<PublicProfile?>(PublicProfile("Old Name 10")) to IllegalStateException("users/blocked-uid-123 denied"),
            listOf<PublicProfile?>(PublicProfile("New Name 20")) to null,
        )

        val values = source.publicProfileWithRetry(logger, retryDelayMs = { 1_000 }).take(2).toList()

        assertEquals(listOf(PublicProfile("Old Name 10"), PublicProfile("New Name 20")), values)
        assertEquals(1_000, currentTime)
        val record = records.single()
        assertEquals(Severity.ERROR, record.severity)
        assertEquals("public_name_listen_failed", record.eventName)
        assertEquals(mapOf("exception" to "IllegalStateException"), record.attributes)
        assertNull(record.throwable, "the throwable's message can carry the doc path")
        assertFalse(record.toString().contains("blocked-uid-123"), "no uid anywhere in the record")
    }

    @Test
    fun aCancellationIsNotRetried() = runTest {
        val source = scripted(emptyList<PublicProfile?>() to CancellationException("stop"))

        assertFailsWith<CancellationException> { source.publicProfileWithRetry(logger, retryDelayMs = { 1 }).toList() }
        assertTrue(records.isEmpty())
    }
}
