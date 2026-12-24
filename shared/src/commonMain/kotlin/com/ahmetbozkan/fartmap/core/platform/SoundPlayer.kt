package com.ahmetbozkan.fartmap.core.platform

import kotlinx.coroutines.flow.StateFlow

/**
 * Plays a fart sound by its cosmetic id (STORY-01-05-04). Never throws. One sound at a time: a new request cancels one
 * still loading and stops one playing. An id without a bundled clip plays nothing. Implemented once in common by
 * [BundledSoundPlayer].
 */
interface SoundPlayer {
    /** The id of the sound playing right now, null when it's quiet. */
    val playing: StateFlow<String?>

    fun play(soundId: String)
}

/**
 * The native seam under [BundledSoundPlayer]: plays one in-memory WAV clip, replacing any clip still playing
 * (`MediaPlayer` on Android, `AVAudioPlayer` with the ambient session on iOS). Called on the main thread only.
 * Playback errors are logged by the implementation, never thrown.
 */
interface AudioClipPlayer {
    fun play(wav: ByteArray)

    fun stop()
}
