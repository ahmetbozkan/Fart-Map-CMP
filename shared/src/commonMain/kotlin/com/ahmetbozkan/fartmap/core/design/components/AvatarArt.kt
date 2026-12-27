package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.avatar_backdraft_dragon
import com.ahmetbozkan.fartmap.resources.avatar_chef_chili
import com.ahmetbozkan.fartmap.resources.avatar_free_bean
import com.ahmetbozkan.fartmap.resources.avatar_free_cloud
import com.ahmetbozkan.fartmap.resources.avatar_gas_monarch
import com.ahmetbozkan.fartmap.resources.avatar_methane_astronaut
import com.ahmetbozkan.fartmap.resources.avatar_phantom_whiff
import com.ahmetbozkan.fartmap.resources.avatar_silent_ninja
import com.ahmetbozkan.fartmap.resources.avatar_toot_bot
import com.ahmetbozkan.fartmap.resources.avatar_wind_wizard
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource

/** What an avatar circle or a collection tile shows. */
@Immutable
sealed interface AvatarArt {
    /** A bundled avatar image: square and transparent, with the drawing inside the central 80 % circle. */
    data class Picture(val image: DrawableResource) : AvatarArt

    /** An emoji, for what has no image: sounds, packs, the official landmark, an unknown avatar. */
    data class Glyph(val text: String) : AvatarArt
}

/**
 * The art of an avatar cosmetic id. An unknown or missing id (an avatar newer than this app) shows the neutral 💨,
 * never a guess at someone else's look.
 */
fun avatarArt(avatarId: String?): AvatarArt =
    avatarImages[avatarId]?.let { AvatarArt.Picture(it) } ?: AvatarArt.Glyph(DEFAULT_AVATAR_GLYPH)

/** The bundled images by catalog item id; `BundledAvatarsParityTest` keeps them equal to the catalog. */
internal val avatarImages: Map<String, DrawableResource> = mapOf(
    "avatar_free_cloud" to Res.drawable.avatar_free_cloud,
    "avatar_free_bean" to Res.drawable.avatar_free_bean,
    "avatar_gas_monarch" to Res.drawable.avatar_gas_monarch,
    "avatar_silent_ninja" to Res.drawable.avatar_silent_ninja,
    "avatar_methane_astronaut" to Res.drawable.avatar_methane_astronaut,
    "avatar_wind_wizard" to Res.drawable.avatar_wind_wizard,
    "avatar_chef_chili" to Res.drawable.avatar_chef_chili,
    "avatar_toot_bot" to Res.drawable.avatar_toot_bot,
    "avatar_phantom_whiff" to Res.drawable.avatar_phantom_whiff,
    "avatar_backdraft_dragon" to Res.drawable.avatar_backdraft_dragon,
)

internal const val DEFAULT_AVATAR_GLYPH = "💨"

/** Draws [art]: a picture at [pictureSize], an emoji at [glyphSize]. Decorative: the owner carries the description. */
@Composable
internal fun ArtContent(art: AvatarArt, pictureSize: Dp, glyphSize: TextUnit, modifier: Modifier = Modifier) {
    when (art) {
        is AvatarArt.Picture -> Image(
            bitmap = imageResource(art.image),
            contentDescription = null,
            // Drawn at about a third of its own size on a pin, so it needs the smoother downscale.
            filterQuality = FilterQuality.Medium,
            modifier = modifier.size(pictureSize),
        )
        is AvatarArt.Glyph -> Text(text = art.text, style = TextStyle(fontSize = glyphSize), modifier = modifier)
    }
}
