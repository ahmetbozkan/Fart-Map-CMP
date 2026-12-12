package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.NearbyFartCard
import com.ahmetbozkan.fartmap.core.design.components.OFFICIAL_MARKER_GLYPH
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.design.components.localizedList
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.presentation.fart.AgeUnit
import com.ahmetbozkan.fartmap.core.presentation.fart.agoText
import com.ahmetbozkan.fartmap.core.presentation.fart.emoji
import com.ahmetbozkan.fartmap.core.presentation.fart.fartAge
import com.ahmetbozkan.fartmap.core.presentation.fart.topReaction
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_carousel_description
import com.ahmetbozkan.fartmap.resources.map_carousel_meta
import com.ahmetbozkan.fartmap.resources.map_carousel_posting
import com.ahmetbozkan.fartmap.resources.map_carousel_reactions_description
import com.ahmetbozkan.fartmap.resources.map_carousel_within_hour
import com.ahmetbozkan.fartmap.resources.map_distance_km
import com.ahmetbozkan.fartmap.resources.map_distance_km_description
import com.ahmetbozkan.fartmap.resources.map_distance_under_km
import com.ahmetbozkan.fartmap.resources.map_distance_under_km_description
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
    LazyRow(
        modifier = modifier.semantics { contentDescription = description },
        contentPadding = PaddingValues(horizontal = Spacing.screenEdge),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(cards, key = { it.id }) { fart ->
            CarouselCard(
                fart = fart,
                nowEpochMs = nowEpochMs,
                distance = fart.distanceFrom(myLocation),
                onClick = { onCardClick(fart.id) },
                modifier = Modifier.width(ComponentSize.nearbyCardWidth),
            )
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
    val ageText = hourLevelAge(nowEpochMs, fart.timestampEpochMs)
    val distanceText = distance?.let { distanceText(it) }
    // A card still posting shows "Posting…" instead of the distance; its spoken label matches.
    val distanceSpoken = distance?.takeUnless { fart.isPending }?.let { distanceSpoken(it) }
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
        avatar = if (fart.isOfficial) OFFICIAL_MARKER_GLYPH else avatarGlyph(fart.avatarId),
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

@Composable
private fun hourLevelAge(nowEpochMs: Long, thenEpochMs: Long): String {
    val age = fartAge(nowEpochMs, thenEpochMs)
    return if (age.unit == AgeUnit.JUST_NOW || age.unit == AgeUnit.MINUTES) {
        stringResource(Res.string.map_carousel_within_hour)
    } else {
        age.agoText()
    }
}

@Composable
private fun distanceText(distance: DistanceBucket): String = when (distance) {
    DistanceBucket.UnderOneKm -> stringResource(Res.string.map_distance_under_km)
    is DistanceBucket.Km -> pluralStringResource(Res.plurals.map_distance_km, distance.km, distance.km)
}

@Composable
private fun distanceSpoken(distance: DistanceBucket): String = when (distance) {
    DistanceBucket.UnderOneKm -> stringResource(Res.string.map_distance_under_km_description)
    is DistanceBucket.Km -> pluralStringResource(Res.plurals.map_distance_km_description, distance.km, distance.km)
}
