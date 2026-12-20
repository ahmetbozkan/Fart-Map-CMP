package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps

private const val WARM_TINT_ALPHA = 0.18f
private val StatBubble = 44.dp

/** The emoji fills most of its bubble. */
private const val STAT_ICON_SP = 26f

/** A flat content card (`c-card`): surface, hairline outline, no glow. [raised] sits one tone higher. */
@Composable
fun FartCard(
    modifier: Modifier = Modifier,
    raised: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Column(
        modifier = modifier
            .background(if (raised) colors.surfaceContainerHigh else colors.surface, shape)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(Spacing.cardPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        content = content,
    )
}

/**
 * One number with an icon bubble (`c-stat`): Total, Streak, Reactions. Stacked (bubble, value, label) so a third of the
 * screen is enough for the label at any text size. The value is set in the numeric family.
 */
@Composable
fun StatCard(
    icon: String,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    warm: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val bubble = if (warm) FartMap.semantic.warning.copy(alpha = WARM_TINT_ALPHA) else colors.primaryContainer
    Column(
        modifier = modifier
            .background(colors.surface, shape)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(StatBubble).background(bubble, CircleShape), contentAlignment = Alignment.Center) {
            Text(icon, style = TextStyle(fontSize = STAT_ICON_SP.sp))
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = NumericFamily,
                fontWeight = FontWeight.Bold
            ),
            color = if (accent) colors.primary else colors.onSurface,
            maxLines = 1,
        )
        Text(
            text = label.displayCaps(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** A small caps label above a block (`c-section`), with an optional text action on the right. */
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title.displayCaps(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        if (action != null && onAction != null) {
            FartButton(text = action, onClick = onAction, variant = ButtonVariant.Text, size = ButtonSize.Small)
        }
    }
}
