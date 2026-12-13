package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_reaction_description
import com.ahmetbozkan.fartmap.resources.component_reaction_mine
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val ReactionShape = RoundedCornerShape(14.dp)
private val ReactionHeight = 50.dp
private val GridCellHeight = 62.dp
private const val GRID_COLUMNS = 3

/**
 * The reaction bar (`c-reacts`). The user's reaction is tinted, outlined and glows, and is announced "you reacted".
 * Counts come from the server; this never computes them. The celebration burst belongs to the caller's screen.
 */
@Composable
fun ReactionRow(
    items: List<ReactionItem>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val mineText = stringResource(Res.string.component_reaction_mine)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items.forEachIndexed { index, item ->
            val counted = pluralStringResource(
                Res.plurals.component_reaction_description,
                item.count,
                item.label,
                item.count
            )
            val description = withState(counted, if (item.mine) mineText else null)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = ReactionHeight)
                    .then(if (item.mine) Modifier.neonGlow(colors.primary, ReactionShape, Glow.sm) else Modifier)
                    .background(if (item.mine) colors.primaryContainer else colors.surfaceContainerHigh, ReactionShape)
                    .border(1.dp, if (item.mine) colors.primary else colors.outlineVariant, ReactionShape)
                    .clip(ReactionShape)
                    .toggleable(value = item.mine, role = Role.Switch, onValueChange = { onToggle(index) })
                    .clearAndSetSemantics { contentDescription = description },
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(item.emoji, style = TextStyle(fontSize = 20.sp))
                // No reactions of this kind yet: just the emoji (the spoken label still says 0).
                if (item.count > 0) {
                    Text(
                        text = item.count.toString(),
                        style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp),
                        color = colors.onSurface,
                    )
                }
            }
        }
    }
}

/**
 * The labeled reaction grid (`c-reactgrid`): the same reactions as [ReactionRow], grown at full height into 3 columns
 * of emoji, name and count (fart-detail screen decision 2). Same "mine" look and the same spoken description.
 */
@Composable
fun ReactionGrid(
    items: List<ReactionItem>,
    onToggle: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val mineText = stringResource(Res.string.component_reaction_mine)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        items.indices.chunked(GRID_COLUMNS).forEach { rowIndices ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                rowIndices.forEach { index ->
                    ReactionCell(items[index], mineText, { onToggle(index) }, Modifier.weight(1f))
                }
                // Keep cells the same width in a short last row.
                repeat(GRID_COLUMNS - rowIndices.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** One grid cell: emoji, then name and count; reads like the row ("Toxic, 12 reactions, you reacted"). */
@Composable
private fun ReactionCell(item: ReactionItem, mineText: String, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val counted = pluralStringResource(Res.plurals.component_reaction_description, item.count, item.label, item.count)
    val description = withState(counted, if (item.mine) mineText else null)
    Column(
        modifier = modifier
            .heightIn(min = GridCellHeight)
            .then(if (item.mine) Modifier.neonGlow(colors.primary, ReactionShape, Glow.sm) else Modifier)
            .background(if (item.mine) colors.primaryContainer else colors.surfaceContainerHigh, ReactionShape)
            .border(1.dp, if (item.mine) colors.primary else colors.outlineVariant, ReactionShape)
            .clip(ReactionShape)
            .toggleable(value = item.mine, role = Role.Switch, onValueChange = { onToggle() })
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(item.emoji, style = TextStyle(fontSize = 22.sp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                color = if (item.mine) colors.onSurface else colors.onSurfaceVariant,
                maxLines = 1,
            )
            if (item.count > 0) {
                Spacer(Modifier.width(Spacing.xs))
                Text(
                    text = item.count.toString(),
                    style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp),
                    color = colors.onSurface,
                )
            }
        }
    }
}
