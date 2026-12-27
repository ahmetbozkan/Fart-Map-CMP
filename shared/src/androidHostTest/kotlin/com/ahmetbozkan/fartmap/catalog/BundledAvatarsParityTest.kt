package com.ahmetbozkan.fartmap.catalog

import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.avatarImages
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Every catalog avatar, free and paid, must ship its image, or the Store sells a stand-in. JVM host only: it reads the
 * catalog files and the WebP files from the source tree (`python art/source/render.py --export` writes them).
 */
class BundledAvatarsParityTest {

    private fun drawableDir(): File =
        generateSequence(File(System.getProperty("user.dir") ?: ".").absoluteFile) { it.parentFile }
            .flatMap { sequenceOf(File(it, "shared/$DRAWABLES"), File(it, DRAWABLES)) }
            .firstOrNull { it.isDirectory }
            ?: error("$DRAWABLES not found above ${System.getProperty("user.dir")}")

    private fun catalogAvatars(): Map<String, String> =
        (CatalogFiles.items(CatalogFiles.STARTER) + CatalogFiles.items(CatalogFiles.LAUNCH))
            .filter { it.getValue("type").jsonPrimitive.content == "AVATAR" }
            .associate { it.getValue("item_id").jsonPrimitive.content to it.getValue("asset_ref").jsonPrimitive.content }

    @Test
    fun everyCatalogAvatarHasItsOwnPicture() {
        val avatars = catalogAvatars()
        assertEquals(LAUNCH_AVATARS, avatars.size, "2 free + 8 paid avatars")
        assertEquals(avatars.keys, avatarImages.keys)
        assertEquals(avatars.size, avatarImages.values.toSet().size, "two avatars share an image")
        avatars.forEach { (id, assetRef) ->
            assertEquals(id, assetRef, "$id: asset_ref must equal item_id")
            assertEquals(AvatarArt.Picture(assertNotNull(avatarImages[id])), avatarArt(id))
        }
    }

    @Test
    fun theBundledFilesAreExactlyTheCatalogAvatarsAsTransparentWebp() {
        val files = drawableDir().listFiles { file -> file.name.startsWith("avatar_") }.orEmpty()
        assertEquals(catalogAvatars().keys.map { "$it.webp" }.sorted(), files.map { it.name }.sorted())
        files.forEach { file ->
            val bytes = file.readBytes()
            assertEquals("RIFF", bytes.decodeToString(0, 4), "${file.name} is not a RIFF file")
            assertEquals("WEBPVP8X", bytes.decodeToString(8, 16), "${file.name} is not an extended WebP file")
            assertTrue(bytes[FLAGS].toInt() and ALPHA_FLAG != 0, "${file.name} has no transparency")
            assertEquals(IMAGE_PX, bytes.size24(WIDTH), "${file.name}: width")
            assertEquals(IMAGE_PX, bytes.size24(HEIGHT), "${file.name}: height")
        }
    }

    @Test
    fun anUnknownOrMissingAvatarShowsTheNeutralStandIn() {
        assertEquals(AvatarArt.Glyph("💨"), avatarArt("avatar_not_in_catalog"))
        assertEquals(AvatarArt.Glyph("💨"), avatarArt(null))
    }

    /** VP8X stores the canvas size minus one, as 24-bit little endian. */
    private fun ByteArray.size24(at: Int): Int =
        (0..2).sumOf { (this[at + it].toInt() and 0xFF) shl (it * Byte.SIZE_BITS) } + 1

    private companion object {
        const val DRAWABLES = "src/commonMain/composeResources/drawable"
        const val LAUNCH_AVATARS = 10
        const val IMAGE_PX = 384
        const val FLAGS = 20
        const val ALPHA_FLAG = 0x10
        const val WIDTH = 24
        const val HEIGHT = 27
    }
}
