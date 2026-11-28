package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.platform.AudioClipPlayer

/** Records what the native seam was asked to do, in order ("stop", or "play:<first byte>"). */
class FakeAudioClipPlayer : AudioClipPlayer {
    val calls = mutableListOf<String>()
    val played = mutableListOf<ByteArray>()

    override fun play(wav: ByteArray) {
        played += wav
        calls += "play:${wav.firstOrNull()}"
    }

    override fun stop() {
        calls += "stop"
    }
}
