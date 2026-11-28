package com.ahmetbozkan.fartmap.catalog

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.platform.BUNDLED_SOUND_IDS
import com.ahmetbozkan.fartmap.core.platform.bundledSoundPath
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every catalog sound, free (STORY-01-05-04) and paid (STORY-01-06-01), must ship a playable clip, or tapping its
 * marker plays nothing. JVM host only: it reads the catalog files and the WAV files from the source tree
 * (`scripts/generate-sounds.mjs` writes them).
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

    private fun catalogSounds(): List<JsonObject> =
        (CatalogFiles.items(CatalogFiles.STARTER) + CatalogFiles.items(CatalogFiles.LAUNCH))
            .filter { it.getValue("type").jsonPrimitive.content == "SOUND" }

    private fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

    @Test
    fun thereAreAtLeastThreeFreeStarterSounds() {
        val free = StarterCosmetics.items.filter { it.type == CosmeticType.SOUND }
        assertTrue(free.size >= MIN_FREE_SOUNDS, "create.md: at least 3 free sounds")
    }

    @Test
    fun everyCatalogSoundHasANonEmptyWavClipNamedByItsAssetRef() {
        val sounds = catalogSounds()
        assertTrue(sounds.size >= MIN_CATALOG_SOUNDS, "ADR-0024: 3 free + 9 paid sounds")
        sounds.forEach { item ->
            val id = item.text("item_id")
            assertEquals(id, item.text("asset_ref"), "$id: asset_ref must equal item_id")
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
    fun theSoundsFolderHoldsOnlyCatalogClips() {
        val bundled = File(resourcesDir(), "files/sounds").listFiles().orEmpty().map { it.name }.sorted()
        val expected = catalogSounds().map { "${it.text("item_id")}.wav" }.sorted()
        assertEquals(expected, bundled)
    }

    @Test
    fun theBundledIdsAreExactlyTheCatalogSounds() {
        assertEquals(catalogSounds().map { it.text("item_id") }.toSet(), BUNDLED_SOUND_IDS)
        assertNull(bundledSoundPath("sound_not_in_catalog"))
    }

    private companion object {
        const val WAV_HEADER_BYTES = 44
        const val MIN_FREE_SOUNDS = 3
        const val MIN_CATALOG_SOUNDS = 12
    }
}
