package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.resources.Res
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import okio.IOException
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.MissingResourceException

/**
 * [SoundPlayer] over the bundled clips (STORY-01-05-04). The latest request wins: a new [play] cancels a clip still
 * loading and stops the one playing, so tapping across markers never overlaps or plays an older sound last.
 *
 * [scope] must run on the main thread (Koin binds `Dispatchers.Main`): [clips] and the in-memory cache are touched only
 * there. A clip is read once per id and kept (three small WAVs). Logs carry no sound id (it comes from other people's
 * farts), only the outcome and the exception class.
 */
@OptIn(ExperimentalResourceApi::class)
class BundledSoundPlayer(
    private val clips: AudioClipPlayer,
    private val scope: CoroutineScope,
    private val logger: Logger,
    private val readAsset: suspend (path: String) -> ByteArray = { Res.readBytes(it) },
) : SoundPlayer {

    private val cache = mutableMapOf<String, ByteArray>()
    private var current: Job? = null

    override fun play(soundId: String) {
        val path = bundledSoundPath(soundId)
        if (path == null) {
            logger.warn(FEATURE, OPERATION, event = "sound_unbundled")
            return
        }
        current?.cancel()
        current = scope.launch {
            clips.stop()
            val wav = try {
                cache[path] ?: readAsset(path).also { cache[path] = it }
            } catch (missing: MissingResourceException) {
                // A bundled id whose file didn't ship (a build problem, caught by BundledSoundsParityTest).
                return@launch readFailed(missing)
            } catch (failure: IOException) {
                // The resource read itself failed (storage, a damaged install); the tap must not crash.
                return@launch readFailed(failure)
            }
            ensureActive()
            // Native playback errors are logged by the AudioClipPlayer itself.
            clips.play(wav)
        }
    }

    private fun readFailed(failure: Exception) = logger.warn(
        FEATURE,
        OPERATION,
        event = "sound_play_failed",
        error = AppError.Unknown,
        attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
    )

    private companion object {
        const val FEATURE = "sound"
        const val OPERATION = "play_sound"
    }
}
