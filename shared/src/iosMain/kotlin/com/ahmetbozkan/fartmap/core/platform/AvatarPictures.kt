package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.observability.Logger
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.MissingResourceException
import org.jetbrains.compose.resources.getDrawableResourceBytes
import org.jetbrains.compose.resources.getSystemResourceEnvironment
import platform.UIKit.UIImage

/**
 * The bundled avatar images as `UIImage`s for the native map markers. MapKit asks for a marker's view synchronously, so
 * the map host calls [load] before it adds the markers. An image that can't be read is logged once and stays out: its
 * marker shows the neutral stand-in.
 */
internal class AvatarPictures(private val logger: Logger) {
    private val images = mutableMapOf<DrawableResource, UIImage?>()

    operator fun get(avatarId: String?): UIImage? = drawable(avatarId)?.let { images[it] }

    suspend fun load(avatarIds: List<String?>) {
        val missing = avatarIds.mapNotNull { drawable(it) }.toSet() - images.keys
        missing.forEach { images[it] = read(it) }
    }

    private fun drawable(avatarId: String?): DrawableResource? = (avatarArt(avatarId) as? AvatarArt.Picture)?.image

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun read(drawable: DrawableResource): UIImage? {
        val image = try {
            UIImage.imageWithData(getDrawableResourceBytes(getSystemResourceEnvironment(), drawable).toNSData())
        } catch (missing: MissingResourceException) {
            warn("avatar_image_missing", missing)
            return null
        }
        if (image == null) warn("avatar_image_unreadable")
        return image
    }

    private fun warn(event: String, cause: Throwable? = null) = logger.warn(
        feature = "map",
        operation = "marker_image",
        event = event,
        attributes = mapOf("reason" to cause?.let { it::class.simpleName }.orEmpty()),
    )
}
