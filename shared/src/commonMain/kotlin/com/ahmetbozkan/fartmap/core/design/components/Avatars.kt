package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_equipped
import com.ahmetbozkan.fartmap.resources.component_equipped_description
import com.ahmetbozkan.fartmap.resources.component_locked
import com.ahmetbozkan.fartmap.resources.component_selected
import org.jetbrains.compose.resources.stringResource

/** Avatar diameters: [Small] 40 (cards, HUD), [Medium] 54 (pickers), [Large] 84 (profile header). */
/** [Card] is the nearby carousel card's avatar. */
enum class AvatarScale(val diameter: Dp) { Small(40.dp), Card(48.dp), Medium(54.dp), Large(84.dp) }

/** Whether a collection item is worn, owned, or still locked. */
enum class CollectionState { Equipped, Owned, Locked }

private const val LOCKED_ALPHA = 0.65f

/** The emoji fills this share of the avatar's diameter (emoji fonts carry their own padding, so half looks lost). */
private const val GLYPH_FILL = 0.62f
private val LockSize = 22.dp
private val TileSize = 72.dp
private val TilePictureSize = 64.dp
private val TileShape = RoundedCornerShape(14.dp)

/**
 * A round avatar (`c-avatar`). [content] is the art; a picture fills the room inside the ring.
 * [ringColor] overrides the ring, e.g. with a flavor color. Locked avatars stay visible, dimmed, with a [LockBadge].
 * Give [label] and [onClick] when it's pickable; it's then announced with its selected or locked state.
 */
@Composable
fun Avatar(
    content: AvatarArt,
    modifier: Modifier = Modifier,
    size: AvatarScale = AvatarScale.Medium,
    selected: Boolean = false,
    locked: Boolean = false,
    ringColor: Color? = null,
    label: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val ring = when {
        selected -> colors.primary
        ringColor != null -> ringColor
        else -> colors.outlineVariant
    }
    val ringWidth = if (selected || ringColor != null) 3.dp else 2.dp
    val description = avatarDescription(label, selected, locked)
    val touch = if (onClick != null) Modifier.minimumInteractiveComponentSize() else Modifier
    Box(modifier = modifier.then(touch).size(size.diameter)) {
        Box(
            modifier = Modifier
                .size(size.diameter)
                .then(if (selected) Modifier.neonGlow(colors.primary, CircleShape, Glow.sm) else Modifier)
                .background(colors.surfaceContainerHigh, CircleShape)
                .border(ringWidth, ring, CircleShape)
                .then(
                    if (onClick != null) {
                        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                )
                .then(
                    if (description != null) {
                        Modifier.clearAndSetSemantics {
                            contentDescription = description
                            if (onClick != null) role = Role.Button
                        }
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            ArtContent(
                art = content,
                pictureSize = size.diameter - ringWidth * 2,
                glyphSize = (size.diameter.value * GLYPH_FILL).sp,
                modifier = Modifier.alpha(if (locked) LOCKED_ALPHA else 1f),
            )
        }
        if (locked) LockBadge(Modifier.align(Alignment.BottomEnd).offset(3.dp, 3.dp))
    }
}

@Composable
private fun avatarDescription(label: String?, selected: Boolean, locked: Boolean): String? {
    if (label == null) return null
    val selectedText = stringResource(Res.string.component_selected)
    val lockedText = stringResource(Res.string.component_locked)
    return when {
        locked -> withState(label, lockedText)
        selected -> withState(label, selectedText)
        else -> label
    }
}

/** The "ON" mark of the worn avatar (`c-tile__on`). */
@Composable
fun EquippedBadge(modifier: Modifier = Modifier) = Text(
    text = stringResource(Res.string.component_equipped),
    style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.ExtraBold, fontSize = 9.sp),
    color = MaterialTheme.colorScheme.onPrimary,
    modifier = modifier
        .background(MaterialTheme.colorScheme.primary, PillShape)
        .padding(horizontal = 6.dp, vertical = 1.dp),
)

/** The lime lock (`c-lock`) on locked avatars and collection items. Decorative: the owner announces "locked". */
@Composable
fun LockBadge(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(LockSize)
            .background(colors.background, CircleShape)
            .border(1.dp, colors.secondary, CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text("🔒", style = TextStyle(fontSize = 11.sp))
    }
}

/**
 * A collection tile (`c-tile`) for the Profile collection row and the Store. Locked tiles stay visible; a tap on one
 * opens the unlock sheet (the caller's [onClick]), never a paywall on its own.
 */
@Composable
fun CollectionTile(
    content: AvatarArt,
    label: String,
    state: CollectionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val suffix = when (state) {
        CollectionState.Equipped -> stringResource(Res.string.component_equipped_description)
        CollectionState.Locked -> stringResource(Res.string.component_locked)
        CollectionState.Owned -> null
    }
    val description = withState(label, suffix)
    Box(
        modifier = modifier
            .width(TileSize)
            .aspectRatio(1f)
            .background(colors.surface, TileShape)
            .border(1.dp, colors.outlineVariant, TileShape)
            .clip(TileShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        ArtContent(
            art = content,
            pictureSize = TilePictureSize,
            glyphSize = 32.sp,
            modifier = Modifier.alpha(if (state == CollectionState.Locked) LOCKED_ALPHA else 1f),
        )
        when (state) {
            CollectionState.Locked -> LockBadge(Modifier.align(Alignment.BottomEnd).padding(6.dp))
            CollectionState.Equipped -> EquippedBadge(Modifier.align(Alignment.TopStart).padding(6.dp))
            CollectionState.Owned -> Unit
        }
    }
}
