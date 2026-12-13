package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.neonGlow

// The fart detail's pieces (fart-detail chunk 3; kit: .c-statcard, .c-dots, .c-gauge, .c-supporter).

private val DetailCardShape = RoundedCornerShape(14.dp)
private val DotSize = 14.dp
private val GaugeHeight = 10.dp
private const val FLAVOR_DOTS = 5

/**
 * A detail stat card (`c-statcard`): a caps [label], a visual ([content]), then [value] with a small [detail] on the
 * right. [description] replaces the whole card for screen readers ("Intensity 72 percent, Rattler").
 */
@Composable
fun DetailStatCard(
    label: String,
    value: String,
    detail: String,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .background(colors.surfaceContainerHigh, DetailCardShape)
            .border(1.dp, colors.outlineVariant, DetailCardShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.md - 2.dp)
            .clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = label.displayCaps(),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily, fontWeight = FontWeight.Bold),
            color = colors.onSurfaceVariant,
        )
        content()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily),
                color = colors.onSurfaceVariant,
            )
        }
    }
}

/** Five dots lit up to [step] in that step's flavor color (`c-dots`). Decorative: the card carries the words. */
@Composable
fun FlavorDots(step: Int, modifier: Modifier = Modifier) {
    val lit = ComponentMath.flavorStep(step)
    val tint = FartMap.flavor.forStep(lit)
    val off = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(FLAVOR_DOTS) { index ->
            val on = index < lit
            Box(
                Modifier
                    .size(DotSize)
                    .then(if (on) Modifier.neonGlow(tint, CircleShape, Glow.sm) else Modifier)
                    .background(if (on) tint else off, CircleShape),
            )
        }
    }
}

/**
 * The intensity gauge (`c-gauge`): the slider's Fresh → Lethal gradient revealed up to [percent], so a low number
 * still reads fresh. Decorative: the card carries the words.
 */
@Composable
fun IntensityGauge(percent: Int, modifier: Modifier = Modifier) {
    val flavor = FartMap.flavor
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val fraction = percent.coerceIn(0, 100) / 100f
    Box(
        modifier
            .fillMaxWidth()
            .height(GaugeHeight)
            .clip(CircleShape)
            .drawBehind {
                drawRect(empty)
                val brush = Brush.horizontalGradient(listOf(flavor.fresh, flavor.stinky, flavor.lethal))
                clipRect(right = size.width * fraction) { drawRect(brush) }
            },
    )
}

/**
 * The supporter badge (`c-supporter`): gold outline and star, never filled, so it never reads as the OFFICIAL tag.
 * [text] is the visible label, [description] what a screen reader says.
 */
@Composable
fun SupporterChip(text: String, description: String, modifier: Modifier = Modifier) {
    val gold = FartMap.semantic.supporter
    Text(
        text = text.displayCaps(),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily, fontWeight = FontWeight.ExtraBold),
        color = gold,
        maxLines = 1,
        modifier = modifier
            .border(1.dp, gold, CircleShape)
            .padding(horizontal = 7.dp, vertical = 1.dp)
            .semantics { contentDescription = description },
    )
}
