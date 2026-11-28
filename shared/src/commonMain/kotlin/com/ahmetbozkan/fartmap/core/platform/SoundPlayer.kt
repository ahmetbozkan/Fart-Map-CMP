package com.ahmetbozkan.fartmap.core.platform

/**
 * Plays a fart sound by its cosmetic id (STORY-01-05-04). Never throws. One sound at a time: a new request cancels one
 * still loading and stops one playing. An id without a bundled clip plays nothing. Implemented once in common by
 * [BundledSoundPlayer].
 */
interface SoundPlayer {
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
