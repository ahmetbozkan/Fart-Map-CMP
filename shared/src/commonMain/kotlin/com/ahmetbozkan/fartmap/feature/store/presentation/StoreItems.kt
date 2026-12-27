package com.ahmetbozkan.fartmap.feature.store.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ArtContent
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.EquippedBadge
import com.ahmetbozkan.fartmap.core.design.components.FartCard
import com.ahmetbozkan.fartmap.core.design.components.LockBadge
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.soundGlyph
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfLabel
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfPack
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.store_all_access
import com.ahmetbozkan.fartmap.resources.store_all_access_line
import com.ahmetbozkan.fartmap.resources.store_all_access_on
import com.ahmetbozkan.fartmap.resources.store_all_access_on_line
import com.ahmetbozkan.fartmap.resources.store_free
import com.ahmetbozkan.fartmap.resources.store_hear
import com.ahmetbozkan.fartmap.resources.store_locked
import com.ahmetbozkan.fartmap.resources.store_one_fart
import com.ahmetbozkan.fartmap.resources.store_open_item
import com.ahmetbozkan.fartmap.resources.store_pack_owned
import com.ahmetbozkan.fartmap.resources.store_pack_size
import com.ahmetbozkan.fartmap.resources.store_worn
import com.ahmetbozkan.fartmap.resources.unlock_included
import com.ahmetbozkan.fartmap.resources.unlock_owned
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val ArtSize = 112.dp
private val ArtGlyphSize = 46.sp
private val PackArtSize = 44.dp
private val PackGlyphSize = 26.sp
private val CardArtSize = 32.sp
private val PriceSize = 14.sp
private val SoundRowHeight = 64.dp
private val SoundTagWidth = 112.dp
private val PriceSkeletonWidth = 44.dp
private val PriceSkeletonHeight = 14.dp
private val Outline = 1.dp
private const val PLAY_GLYPH = "▶" // strings-ok: a decorative glyph, not text
private const val PLAYING_GLYPH = "♪" // strings-ok: a decorative glyph, not text
private const val OFFER_GLYPH = "🌈" // strings-ok: a decorative glyph, not text
private const val ACTIVE_GLYPH = "⭐" // strings-ok: a decorative glyph, not text
private const val GO_GLYPH = "›" // strings-ok: a decorative glyph, not text

/** What an item or pack says at its end: its price, a lock, or why it's usable. Always words or a price, never colour alone. */
@Composable
internal fun ShelfTag(label: ShelfLabel, tag: PriceTag, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    when (label) {
        ShelfLabel.LOCKED -> PriceText(tag, modifier)
        ShelfLabel.ONE_FART -> Status(Res.string.store_one_fart, modifier)
        ShelfLabel.INCLUDED -> Status(Res.string.unlock_included, modifier)
        ShelfLabel.OWNED -> Status(Res.string.unlock_owned, modifier)
        ShelfLabel.FREE -> Text(
            text = stringResource(Res.string.store_free),
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = modifier,
        )
    }
}

@Composable
private fun Status(text: StringResource, modifier: Modifier = Modifier) = Text(
    text = stringResource(text),
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.primary,
    textAlign = TextAlign.Center,
    modifier = modifier,
)

@Composable
private fun PriceText(tag: PriceTag, modifier: Modifier = Modifier) {
    when (tag) {
        is PriceTag.Price -> Text(
            text = tag.text,
            style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = PriceSize),
            color = MaterialTheme.colorScheme.secondary,
            modifier = modifier,
        )
        PriceTag.Loading -> {
            val loading = stringResource(Res.string.state_loading)
            Skeleton(
                modifier
                    .size(PriceSkeletonWidth, PriceSkeletonHeight)
                    .semantics { contentDescription = loading },
            )
        }
        PriceTag.Lock -> {
            val locked = stringResource(Res.string.store_locked)
            Box(modifier.semantics { contentDescription = locked }) { LockBadge() }
        }
    }
}

/** A square avatar tile with its name and [ShelfTag]; the whole cell opens the sheet. */
@Composable
internal fun AvatarCell(shelfItem: ShelfItem, tag: PriceTag, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val worn = stringResource(Res.string.store_worn)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .opens(onTap),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(colors.surface, shape)
                .border(Outline, if (shelfItem.isWorn) colors.primary else colors.outlineVariant, shape),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative: the name is read right after it.
            ArtContent(
                art = avatarArt(shelfItem.item.id),
                pictureSize = ArtSize,
                glyphSize = ArtGlyphSize,
                modifier = Modifier.clearAndSetSemantics { },
            )
            if (shelfItem.isWorn) {
                EquippedBadge(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(Spacing.sm)
                        .clearAndSetSemantics { contentDescription = worn },
                )
            }
        }
        Text(
            text = shelfItem.item.name,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
        )
        ShelfTag(shelfItem.label, tag)
    }
}

/** ▶ plays right here; the rest of the row opens the sheet (decision 8). */
@Composable
internal fun SoundRow(
    shelfItem: ShelfItem,
    tag: PriceTag,
    isPlaying: Boolean,
    onHear: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier = modifier.fillMaxWidth()) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SoundRowHeight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlayButton(shelfItem.item.name, isPlaying, onHear)
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = SoundRowHeight)
                .opens(onTap)
                .padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = shelfItem.item.name, style = MaterialTheme.typography.titleSmall)
                shelfItem.item.description?.let { Muted(it) }
            }
            // Capped: with large text the label wraps instead of squeezing out the name.
            ShelfTag(shelfItem.label, tag, Modifier.widthIn(max = SoundTagWidth))
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun PlayButton(name: String, isPlaying: Boolean, onHear: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val hear = stringResource(Res.string.store_hear, name)
    Box(
        modifier = Modifier
            .size(Spacing.minTouchTarget)
            .then(if (isPlaying) Modifier.neonGlow(colors.primary, CircleShape, Glow.sm) else Modifier)
            .background(if (isPlaying) colors.primary else colors.surfaceContainerHigh, CircleShape)
            .border(Outline, colors.outlineVariant, CircleShape)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onHear)
            .clearAndSetSemantics {
                contentDescription = hear
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isPlaying) PLAYING_GLYPH else PLAY_GLYPH,
            color = if (isPlaying) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** What's inside, then the size or "You own 1 of 3" (not for subscribers, who can use it all) and the [ShelfTag]. */
@Composable
internal fun PackCard(shelfPack: ShelfPack, state: StoreState, onTap: () -> Unit, modifier: Modifier = Modifier) {
    val pack = shelfPack.pack
    val size = pack.itemIds.size
    val partlyOwned = shelfPack.label == ShelfLabel.LOCKED && shelfPack.ownedCount > 0 && !state.hasAllAccess
    FartCard(modifier = modifier.clip(MaterialTheme.shapes.medium).opens(onTap)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            shelfPack.items.forEach {
                ArtContent(
                    art = if (it.type == CosmeticType.AVATAR) avatarArt(it.id) else AvatarArt.Glyph(soundGlyph(it.id)),
                    pictureSize = PackArtSize,
                    glyphSize = PackGlyphSize,
                    modifier = Modifier.clearAndSetSemantics { },
                )
            }
        }
        Text(text = pack.name, style = MaterialTheme.typography.titleMedium)
        pack.description?.let { Muted(it) }
        Spacer(Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Muted(
                text = if (partlyOwned) {
                    pluralStringResource(Res.plurals.store_pack_owned, size, shelfPack.ownedCount, size)
                } else {
                    pluralStringResource(Res.plurals.store_pack_size, size, size)
                },
                modifier = Modifier.weight(1f),
            )
            ShelfTag(shelfPack.label, state.priceTag(pack.id))
        }
    }
}

/** The way to the paywall, or to what a subscriber has. */
@Composable
internal fun AllAccessCard(isOn: Boolean, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isOn) colors.surface else colors.surfaceContainerHigh, shape)
            .border(Outline, if (isOn) colors.primary else colors.secondary, shape)
            .opens(onOpen)
            .padding(Spacing.cardPadding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) { AllAccessContent(isOn) }
}

@Composable
private fun RowScope.AllAccessContent(isOn: Boolean) {
    Glyph(if (isOn) ACTIVE_GLYPH else OFFER_GLYPH, TextStyle(fontSize = CardArtSize))
    Column(modifier = Modifier.weight(1f)) {
        if (isOn) {
            Text(stringResource(Res.string.store_all_access_on), style = MaterialTheme.typography.titleMedium)
        } else {
            Text(
                text = stringResource(Res.string.store_all_access).displayCaps(),
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        Muted(stringResource(if (isOn) Res.string.store_all_access_on_line else Res.string.store_all_access_line))
    }
    val go = if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
    Glyph(GO_GLYPH, MaterialTheme.typography.headlineSmall.copy(color = go))
}

/** Decorative: the name is read right after it. */
@Composable
private fun Glyph(glyph: String, style: TextStyle) =
    Text(text = glyph, style = style, modifier = Modifier.clearAndSetSemantics { })

@Composable
private fun Muted(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = modifier,
)

@Composable
private fun Modifier.opens(onTap: () -> Unit): Modifier =
    clickable(onClickLabel = stringResource(Res.string.store_open_item), role = Role.Button, onClick = onTap)
