package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.fakes.FakeAudioClipPlayer
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okio.IOException
import org.jetbrains.compose.resources.MissingResourceException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class BundledSoundPlayerTest {
    private val clips = FakeAudioClipPlayer()
    private val logs = mutableListOf<LogRecord>()
    private val logger = Logger(listOf(LogSink { logs += it }))
    private val reads = mutableListOf<String>()

    private val classic = "sound_free_classic"
    private val thunder = "sound_free_thunder"

    private fun TestScope.player(read: suspend (String) -> ByteArray = ::bytesFor) =
        BundledSoundPlayer(clips, backgroundScope, logger) { path ->
            reads += path
            read(path)
        }

    /** One distinct first byte per clip, so the fake's log shows which one played. */
    private fun bytesFor(path: String): ByteArray = byteArrayOf(if (path.contains("thunder")) 2 else 1, 0, 0)

    @Test
    fun aBundledIdPlaysItsClip() = runTest {
        val player = player()

        player.play(classic)
        runCurrent()

        assertEquals(listOf("files/sounds/$classic.wav"), reads)
        assertEquals(listOf("stop", "play:1"), clips.calls)
        assertTrue(logs.isEmpty())
    }

    @Test
    fun playingNamesTheSoundUntilItEndsOrAnotherStarts() = runTest {
        val player = player { wav(millis = 500) }
        assertNull(player.playing.value)

        player.play(classic)
        runCurrent()
        advanceTimeBy(400)
        assertEquals(classic, player.playing.value)

        player.play(thunder)
        runCurrent()
        assertEquals(thunder, player.playing.value)
        advanceTimeBy(400) // the first one's time is up, but it isn't playing anymore
        assertEquals(thunder, player.playing.value)
        advanceTimeBy(101)
        assertNull(player.playing.value)
    }

    @Test
    fun aHeaderlessClipHasNoLength() {
        assertEquals(500.milliseconds, wavDuration(wav(millis = 500)))
        assertEquals(Duration.ZERO, wavDuration(byteArrayOf(1, 2, 3)))
        assertEquals(Duration.ZERO, wavDuration(ByteArray(100)))
    }

    /** 1,000 bytes per second, so the data is as long as [millis]. */
    private fun wav(millis: Int) = ByteArray(44 + millis).also {
        it[28] = 0xE8.toByte()
        it[29] = 0x03
    }

    @Test
    fun anUnbundledIdPlaysNothingAndWarnsWithoutTheId() = runTest {
        val player = player()

        player.play("sound_paid_tuba")
        runCurrent()

        assertTrue(clips.calls.isEmpty())
        assertTrue(reads.isEmpty())
        assertEquals("sound_unbundled", logs.single().eventName)
        assertFalse(logs.single().attributes.values.any { it.contains("tuba") })
    }

    @Test
    fun aMissingFileWarnsAndDoesNotThrow() = runTest {
        val player = player { throw MissingResourceException(it) }

        player.play(classic)
        runCurrent()

        assertEquals(listOf("stop"), clips.calls)
        assertEquals("sound_play_failed", logs.single().eventName)
        assertEquals("MissingResourceException", logs.single().attributes["exception"])
    }

    @Test
    fun aFailedReadWarnsAndDoesNotThrow() = runTest {
        val player = player { throw IOException("damaged install") }

        player.play(classic)
        runCurrent()

        assertEquals(listOf("stop"), clips.calls)
        assertEquals("sound_play_failed", logs.single().eventName)
        assertEquals("IOException", logs.single().attributes["exception"])
    }

    @Test
    fun theLatestRequestWinsEvenWhenTheEarlierReadIsSlower() = runTest {
        val slowClassic = CompletableDeferred<Unit>()
        val player = player { path ->
            if (path.contains("classic")) slowClassic.await()
            bytesFor(path)
        }

        player.play(classic)
        runCurrent()
        player.play(thunder)
        runCurrent()
        slowClassic.complete(Unit)
        runCurrent()

        assertEquals(listOf("play:2"), clips.calls.filter { it.startsWith("play") })
        assertTrue(logs.isEmpty(), "a cancelled request is not a failure")
    }

    @Test
    fun eachNewRequestStopsTheClipStillPlaying() = runTest {
        val player = player()

        player.play(classic)
        runCurrent()
        player.play(thunder)
        runCurrent()

        assertEquals(listOf("stop", "play:1", "stop", "play:2"), clips.calls)
    }

    @Test
    fun aClipIsReadOncePerId() = runTest {
        val player = player()

        player.play(classic)
        runCurrent()
        player.play(classic)
        runCurrent()

        assertEquals(1, reads.size)
        assertEquals(2, clips.played.size)
    }

    @Test
    fun onlyStarterSoundsAreBundled() {
        assertEquals("files/sounds/$classic.wav", bundledSoundPath(classic))
        assertNull(bundledSoundPath("sound_paid_tuba"))
        assertTrue(hasBundledSound(thunder))
        assertFalse(hasBundledSound(null))
        assertFalse(hasBundledSound(""))
    }
}
