package com.ahmetbozkan.fartmap.catalog

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.platform.bundledSoundPath
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Every free starter sound must ship a playable clip (STORY-01-05-04), or tapping its marker plays nothing. JVM host
 * only: it reads the WAV files from the source tree (`scripts/generate-starter-sounds.mjs` writes them).
 */
class BundledSoundsParityTest {

    private fun resourcesDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "shared/src/commonMain/composeResources")
            if (candidate.isDirectory) return candidate
            val inModule = File(dir, "src/commonMain/composeResources")
            if (inModule.isDirectory) return inModule
            dir = dir.parentFile
        }
        error("composeResources not found above ${System.getProperty("user.dir")}")
    }

    @Test
    fun everyStarterSoundHasANonEmptyWavClip() {
        val soundIds = StarterCosmetics.items.filter { it.type == CosmeticType.SOUND }.map { it.id }
        assertEquals(3, soundIds.size, "create.md: at least 3 free sounds")
        soundIds.forEach { id ->
            val path = assertNotNull(bundledSoundPath(id), "no bundled path for $id")
            val file = File(resourcesDir(), path)
            assertTrue(file.isFile, "missing $path")
            val bytes = file.readBytes()
            assertTrue(bytes.size > WAV_HEADER_BYTES, "$path holds no audio")
            assertEquals("RIFF", bytes.decodeToString(0, 4), "$path is not a RIFF file")
            assertEquals("WAVE", bytes.decodeToString(8, 12), "$path is not a WAVE file")
        }
    }

    @Test
    fun theSoundsFolderHoldsOnlyStarterClips() {
        val bundled = File(resourcesDir(), "files/sounds").listFiles().orEmpty().map { it.name }.sorted()
        val expected = StarterCosmetics.items.filter { it.type == CosmeticType.SOUND }.map { "${it.id}.wav" }.sorted()
        assertEquals(expected, bundled)
    }

    private companion object {
        const val WAV_HEADER_BYTES = 44
    }
}
