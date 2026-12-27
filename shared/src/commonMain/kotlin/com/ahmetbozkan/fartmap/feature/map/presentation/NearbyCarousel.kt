package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.NearbyFartCard
import com.ahmetbozkan.fartmap.core.design.components.OFFICIAL_MARKER_GLYPH
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.design.components.localizedList
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.presentation.fart.DistanceBucket
import com.ahmetbozkan.fartmap.core.presentation.fart.distanceFrom
import com.ahmetbozkan.fartmap.core.presentation.fart.emoji
import com.ahmetbozkan.fartmap.core.presentation.fart.fartAge
import com.ahmetbozkan.fartmap.core.presentation.fart.hourLevelText
import com.ahmetbozkan.fartmap.core.presentation.fart.spoken
import com.ahmetbozkan.fartmap.core.presentation.fart.text
import com.ahmetbozkan.fartmap.core.presentation.fart.topReaction
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_carousel_description
import com.ahmetbozkan.fartmap.resources.map_carousel_meta
import com.ahmetbozkan.fartmap.resources.map_carousel_posting
import com.ahmetbozkan.fartmap.resources.map_carousel_reactions_description
import com.ahmetbozkan.fartmap.resources.map_official_tag
import com.ahmetbozkan.fartmap.resources.map_official_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The nearby carousel (journey decision 7): [cards] newest first, swiped sideways; a tap opens the fart through the
 * ViewModel ([MapAction.CarouselCardTapped]). The first card starts at the screen edge; the next one peeks.
 */
@Composable
fun NearbyCarousel(
    cards: List<MapFart>,
    nowEpochMs: Long,
    myLocation: DeviceLocation?,
    onCardClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.map_carousel_description)
    // A plain scrolling row (at most 20 cards), so every card can take the tallest card's height.
    Row(
        modifier = modifier
            .semantics { contentDescription = description }
            .horizontalScroll(rememberScrollState())
            .height(IntrinsicSize.Max)
            .padding(horizontal = Spacing.screenEdge),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        cards.forEach { fart ->
            key(fart.id) {
                CarouselCard(
                    fart = fart,
                    nowEpochMs = nowEpochMs,
                    distance = fart.distanceFrom(myLocation),
                    onClick = { onCardClick(fart.id) },
                    modifier = Modifier.width(ComponentSize.nearbyCardWidth).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun CarouselCard(
    fart: MapFart,
    nowEpochMs: Long,
    distance: DistanceBucket?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val title = if (fart.isOfficial) {
        stringResource(Res.string.map_official_title)
    } else {
        stringResource(flavorName(fart.flavorLevel))
    }
    val snippet = fart.description?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
    val ageText = fartAge(nowEpochMs, fart.timestampEpochMs).hourLevelText()
    val distanceText = distance?.text()
    // A card still posting shows "Posting…" instead of the distance; its spoken label matches.
    val distanceSpoken = distance?.takeUnless { fart.isPending }?.spoken()
    val meta = when {
        fart.isPending -> stringResource(Res.string.map_carousel_posting)
        distanceText != null -> stringResource(Res.string.map_carousel_meta, ageText, distanceText)
        else -> ageText
    }
    val top = fart.reactionBreakdown.topReaction()?.takeIf { fart.reactionCount > 0 }
    val reactionsSpoken = top?.let {
        pluralStringResource(Res.plurals.map_carousel_reactions_description, fart.reactionCount, fart.reactionCount)
    }
    val spoken = localizedList(
        listOfNotNull(title, snippet, if (fart.isPending) meta else ageText, distanceSpoken, reactionsSpoken),
    )
    NearbyFartCard(
        avatar = if (fart.isOfficial) AvatarArt.Glyph(OFFICIAL_MARKER_GLYPH) else avatarArt(fart.avatarId),
        ringColor = if (fart.isOfficial) FartMap.semantic.official else FartMap.flavor.forStep(fart.flavorLevel),
        title = title,
        meta = meta,
        contentDescription = spoken,
        onClick = onClick,
        modifier = modifier,
        snippet = snippet,
        reaction = top?.let { it.emoji() to compactCount(fart.reactionCount) },
        tag = if (fart.isOfficial) stringResource(Res.string.map_official_tag) else null,
        pending = fart.isPending,
    )
}
