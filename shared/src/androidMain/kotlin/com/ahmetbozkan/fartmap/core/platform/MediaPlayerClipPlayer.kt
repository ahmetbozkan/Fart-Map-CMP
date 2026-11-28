package com.ahmetbozkan.fartmap.core.platform

import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlin.math.min

/**
 * [AudioClipPlayer] on `MediaPlayer`, reading the clip straight from memory (no temp file). A short sonification on
 * the media stream; no audio focus is requested, so the user's music keeps playing. One player at a time, released on
 * completion, on error and when replaced. Main thread only (the callbacks arrive on the creating thread's looper).
 */
internal class MediaPlayerClipPlayer(private val logger: Logger) : AudioClipPlayer {

    private var player: MediaPlayer? = null

    override fun play(wav: ByteArray) {
        stop()
        val next = MediaPlayer()
        player = next
        try {
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            next.setDataSource(InMemoryDataSource(wav))
            next.setOnPreparedListener { it.start() }
            next.setOnCompletionListener { release(it) }
            next.setOnErrorListener { failed, what, extra ->
                logFailure(mapOf("what" to what.toString(), "extra" to extra.toString()))
                release(failed)
                true
            }
            next.prepareAsync()
        } catch (failure: IllegalStateException) {
            logFailure(mapOf("exception" to failure::class.simpleName.orEmpty()))
            release(next)
        } catch (failure: IllegalArgumentException) {
            logFailure(mapOf("exception" to failure::class.simpleName.orEmpty()))
            release(next)
        }
    }

    override fun stop() {
        player?.let(::release)
    }

    private fun release(target: MediaPlayer) {
        target.release()
        if (player === target) player = null
    }

    private fun logFailure(attributes: Map<String, String>) = logger.warn(
        feature = "sound",
        operation = "play_clip",
        event = "clip_play_failed",
        error = AppError.Unknown,
        attributes = attributes,
    )
}

/** Serves one in-memory clip to `MediaPlayer`. */
private class InMemoryDataSource(private val data: ByteArray) : MediaDataSource() {
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position >= data.size) return END_OF_STREAM
        val count = min(size, data.size - position.toInt())
        data.copyInto(buffer, destinationOffset = offset, startIndex = position.toInt(), endIndex = position.toInt() + count)
        return count
    }

    override fun getSize(): Long = data.size.toLong()

    override fun close() {
        // Nothing to release: the bytes belong to the caller's cache.
    }

    private companion object {
        const val END_OF_STREAM = -1
    }
}
