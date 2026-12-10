package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_cluster_description
import com.ahmetbozkan.fartmap.resources.component_you_are_here
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MarkerSize = 46.dp
private val ClusterSize = 50.dp
private val MeDot = 18.dp
private val MeHalo = 34.dp
private const val PENDING_ALPHA = 0.5f
private const val CLUSTER_FILL_ALPHA = 0.18f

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
            .alpha(if (pending) PENDING_ALPHA else 1f)
            .then(if (mine) Modifier.neonGlow(colors.primary, CircleShape, Glow.sm) else Modifier)
            .background(colors.surfaceContainerHigh, CircleShape)
            .border(3.dp, FartMap.flavor.forStep(flavorStep), CircleShape)
            .clearAndSetSemantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Text(content, style = TextStyle(fontSize = 23.sp))
    }
}

/** A cluster of markers (`c-cluster`) with its count. */
@Composable
fun ClusterMarker(count: Int, modifier: Modifier = Modifier) {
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
            text = count.toString(),
            style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp),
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
