package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.glowSafeAlpha
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_cluster_description
import com.ahmetbozkan.fartmap.resources.component_you_are_here
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MarkerSize = MapMarkerGeometry.marker
private val ClusterSize = MapMarkerGeometry.cluster
private val MeDot = MapMarkerGeometry.meDot
private val MeHalo = MapMarkerGeometry.meHalo
private const val PENDING_ALPHA = MapMarkerGeometry.PENDING_ALPHA
private const val CLUSTER_FILL_ALPHA = MapMarkerGeometry.CLUSTER_FILL_ALPHA

/**
 * The art an avatar cosmetic id stands for: an emoji stand-in until the art bible ships images. An unknown or missing
 * id shows the neutral 💨, never a guess at someone else's look.
 */
fun avatarGlyph(avatarId: String?): String = avatarGlyphs[avatarId] ?: DEFAULT_AVATAR_GLYPH

private const val DEFAULT_AVATAR_GLYPH = "💨"
private val avatarGlyphs = mapOf(
    "avatar_free_bean" to "🫘",
    "avatar_free_cloud" to "☁️",
)

/**
 * The glyph a sound cosmetic id stands for on the Log Fart sound tiles: picked by a keyword in the id (catalog ids are
 * descriptive, e.g. `sound_paid_tuba`), the neutral 🔊 when nothing matches.
 */
fun soundGlyph(soundId: String): String =
    soundGlyphs.firstOrNull { (keyword, _) -> soundId.contains(keyword) }?.second ?: DEFAULT_SOUND_GLYPH

private const val DEFAULT_SOUND_GLYPH = "🔊"
private val soundGlyphs = listOf(
    "chair" to "🪑",
    "classic" to "💨",
    "thunder" to "⛈️",
    "squeak" to "🐭",
    "tuba" to "📯",
    "trumpet" to "🎺",
    "foghorn" to "🚢",
    "duck" to "🦆",
    "balloon" to "🎈",
    "drum" to "🥁",
    "motorboat" to "🚤",
    "bubble" to "🛁",
    "rapid" to "💥",
)

/** The glyph inside an official landmark marker (`mockups/map.html` frame 1). */
const val OFFICIAL_MARKER_GLYPH = "🏛️"

/**
 * A fart marker (`c-marker`): the avatar in a flavor-colored ring. The user's own glows; one still sending is half
 * transparent (the caller also says "posting" in [contentDescription], so it isn't carried by opacity alone).
 * These are Compose visuals; the explore-map epic draws them onto the native map. Public markers sit on the fuzzed
 * area, never the exact spot, and the description never includes coordinates.
 */
@Composable
fun FartMarker(
    content: String,
    flavorStep: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    mine: Boolean = false,
    pending: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .size(MarkerSize)
            .glowSafeAlpha(if (pending) PENDING_ALPHA else 1f)
            .then(if (mine) Modifier.neonGlow(colors.primary, CircleShape, Glow.sm) else Modifier)
            .background(colors.surfaceContainerHigh, CircleShape)
            .border(3.dp, FartMap.flavor.forStep(flavorStep), CircleShape)
            .clearAndSetSemantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(content, style = TextStyle(fontSize = MapMarkerGeometry.GLYPH_SP.sp))
    }
}

/** A cluster of markers (`c-cluster`) with its count; [label] overrides the shown number (e.g. "1.2k"). */
@Composable
fun ClusterMarker(count: Int, modifier: Modifier = Modifier, label: String = count.toString()) {
    val colors = MaterialTheme.colorScheme
    val description = pluralStringResource(Res.plurals.component_cluster_description, count, count)
    Box(
        modifier = modifier
            .size(ClusterSize)
            .background(colors.primary.copy(alpha = CLUSTER_FILL_ALPHA), CircleShape)
            .border(2.dp, colors.primary, CircleShape)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp),
            color = colors.primary,
        )
    }
}

/**
 * An official landmark marker ("Fart Map Official", explore-map decision 12): [content] in a gold ring with a gold glow,
 * a ⭐ badge and the [tag] under it. No flavor color and no avatar: it marks a place, never a person. A spacer as tall
 * as the tag sits above the ring, so the ring is the visual's centre and the marker centres on its point.
 */
@Composable
fun OfficialMarker(content: String, tag: String, contentDescription: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val gold = FartMap.semantic.official
    val g = MapMarkerGeometry
    Column(
        modifier = modifier.clearAndSetSemantics { this.contentDescription = contentDescription },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(g.officialTagGap),
    ) {
        Spacer(Modifier.height(g.officialTagHeight))
        Box(Modifier.size(g.marker)) {
            Box(
                modifier = Modifier
                    .size(g.marker)
                    .neonGlow(gold, CircleShape, Glow.md)
                    .background(colors.surfaceContainerHigh, CircleShape)
                    .border(g.markerRing, gold, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(content, style = TextStyle(fontSize = g.GLYPH_SP.sp))
            }
            Text(
                text = "⭐", // strings-ok: a badge glyph, not text
                style = TextStyle(fontSize = g.STAR_SP.sp),
                modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp),
            )
        }
        Box(
            modifier = Modifier
                .height(g.officialTagHeight)
                .background(gold, RoundedCornerShape(g.officialTagCorner))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = tag,
                style = TextStyle(
                    fontFamily = NumericFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = g.TAG_SP.sp,
                    letterSpacing = 0.7.sp,
                ),
                color = FartMap.semantic.onOfficial,
            )
        }
    }
}

/**
 * A regional count bubble on the zoomed-out map: the farts of the last 7 days in a cell, [label] being the formatted
 * count. It grows with [size]; no place name (explore-map decision 13).
 */
@Composable
fun RegionBubble(label: String, size: BubbleSize, contentDescription: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val g = MapMarkerGeometry
    Box(
        modifier = modifier
            .size(g.regionSize(size))
            .neonGlow(colors.primary, CircleShape, Glow.sm)
            .background(colors.primary.copy(alpha = g.REGION_FILL_ALPHA), CircleShape)
            .border(g.regionRing, colors.primary.copy(alpha = g.REGION_RING_ALPHA), CircleShape)
            .clearAndSetSemantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = NumericFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = g.regionLabelSp(size).sp,
            ),
            color = colors.primary,
        )
    }
}

/** The user's position (`c-me`): a glowing dot with a halo, and the "You are here" tag when [showTag]. */
@Composable
fun YouAreHere(modifier: Modifier = Modifier, showTag: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    val label = stringResource(Res.string.component_you_are_here)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = label },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(MeHalo).background(colors.primary.copy(alpha = CLUSTER_FILL_ALPHA), CircleShape),
            Alignment.Center
        ) {
            Box(
                Modifier
                    .size(MeDot)
                    .neonGlow(colors.primary, CircleShape, Glow.md)
                    .background(colors.primary, CircleShape)
                    .border(3.dp, colors.background, CircleShape),
            )
        }
        if (showTag) {
            Text(
                text = label,
                style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                color = colors.primary,
                modifier = Modifier
                    .background(colors.surface, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.outlineVariant, RoundedCornerShape(8.dp))
                    .padding(horizontal = Spacing.sm + 2.dp, vertical = 5.dp),
            )
        }
    }
}
