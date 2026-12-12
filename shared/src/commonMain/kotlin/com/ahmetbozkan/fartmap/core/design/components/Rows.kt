package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps

private val DotSize = 10.dp
private val RowMinHeight = 56.dp
private val NearbyShape = RoundedCornerShape(18.dp)
private val NearbyMinWidth = 220.dp
private const val PENDING_CARD_ALPHA = 0.5f
private const val OFFICIAL_BORDER_ALPHA = 0.6f

/**
 * A diary row (`c-row`) on Profile: flavor dot, title, subtitle (flavor name and time, so flavor isn't color alone),
 * and a trailing value like "😂 42". It reads as one item to a screen reader.
 */
@Composable
fun DiaryRow(
    flavorStep: Int,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = RowMinHeight)
                .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
                .semantics(mergeDescendants = true) {}
                .padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(DotSize).background(FartMap.flavor.forStep(flavorStep), CircleShape))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = NumericFamily),
                    color = colors.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

/**
 * A card in the map's nearby carousel (`c-nearby`, `screens/nearby-carousel.md`): the avatar in a ringed circle
 * (flavor color, gold for an official landmark), a [title], an optional one-line [snippet], a [meta] line (hour-level
 * age, coarse distance), and the top reaction with the total when there is one. [contentDescription] is the whole
 * card for screen readers. A card still posting is half transparent (its meta says so too). A tap opens the fart.
 */
@Suppress("LongParameterList") // the card's approved contents, all display values
@Composable
fun NearbyFartCard(
    avatar: String,
    ringColor: Color,
    title: String,
    meta: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    snippet: String? = null,
    reaction: Pair<String, String>? = null,
    tag: String? = null,
    pending: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (tag != null) ringColor.copy(alpha = OFFICIAL_BORDER_ALPHA) else colors.outlineVariant
    Row(
        modifier = modifier
            .widthIn(min = NearbyMinWidth)
            .alpha(if (pending) PENDING_CARD_ALPHA else 1f)
            .background(colors.surface.copy(alpha = GLASS_ALPHA), NearbyShape)
            .border(1.dp, borderColor, NearbyShape)
            .clip(NearbyShape)
            .clickable(role = Role.Button, onClick = onClick)
            .clearAndSetSemantics { this.contentDescription = contentDescription }
            .padding(Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Avatar(content = avatar, size = AvatarScale.Small, ringColor = ringColor)
        Column(modifier = Modifier.weight(1f)) {
            NearbyTitle(title = title, tag = tag, tagColor = ringColor)
            if (snippet != null) {
                Text(
                    snippet,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                meta,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = NumericFamily),
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (reaction != null) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(reaction.first, style = MaterialTheme.typography.titleMedium)
                Text(
                    reaction.second,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily),
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** The card's title, with the official tag after it when there is one. */
@Composable
private fun NearbyTitle(title: String, tag: String?, tagColor: Color, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (tag != null) {
            Text(
                text = tag.displayCaps(),
                style = MaterialTheme.typography.labelSmall,
                color = FartMap.semantic.onOfficial,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = Spacing.xs)
                    .background(tagColor, RoundedCornerShape(Spacing.xs))
                    .padding(horizontal = Spacing.xs),
            )
        }
    }
}
