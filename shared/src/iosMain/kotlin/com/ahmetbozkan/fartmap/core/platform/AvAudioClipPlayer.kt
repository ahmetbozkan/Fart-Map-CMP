@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.create

/**
 * [AudioClipPlayer] on `AVAudioPlayer`. The ambient session respects the silent switch and mixes with other audio, so
 * a marker sound never stops the user's music. The current player is kept referenced (ARC would end playback) and
 * stopped when replaced. Main thread only. A failed session setup is logged and playback still tries.
 */
internal class AvAudioClipPlayer(private val logger: Logger) : AudioClipPlayer {

    private var player: AVAudioPlayer? = null
    private var sessionReady = false

    override fun play(wav: ByteArray) {
        stop()
        if (wav.isEmpty()) return
        prepareSession()
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            val next = AVAudioPlayer(data = wav.toNSData(), error = error.ptr)
            val failure = error.value
            if (failure != null) {
                logFailure("player_init", failure)
                return
            }
            player = next
            next.prepareToPlay()
            next.play()
        }
    }

    override fun stop() {
        player?.stop()
        player = null
    }

    private fun prepareSession() {
        if (sessionReady) return
        memScoped {
            val error = alloc<ObjCObjectVar<NSError?>>()
            AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, error = error.ptr)
            // Retried on the next play when it failed, so a transient error doesn't lose the ambient behaviour.
            val failure = error.value
            if (failure == null) sessionReady = true else logFailure("session_category", failure)
        }
    }

    private fun logFailure(step: String, error: NSError) = logger.warn(
        feature = "sound",
        operation = "play_clip",
        event = "clip_play_failed",
        error = AppError.Unknown,
        attributes = mapOf("step" to step, "code" to error.code.toString()),
    )
}

/** Copies the clip into an `NSData` (the Kotlin array's memory is pinned only for the copy). */
internal fun ByteArray.toNSData(): NSData = usePinned { pinned ->
    NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
}
