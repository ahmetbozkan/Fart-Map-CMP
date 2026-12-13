package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.components.ReactionGrid
import com.ahmetbozkan.fartmap.core.design.components.ReactionItem
import com.ahmetbozkan.fartmap.core.design.components.ReactionRow
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.reaction_dead
import com.ahmetbozkan.fartmap.resources.reaction_legend
import com.ahmetbozkan.fartmap.resources.reaction_rip
import com.ahmetbozkan.fartmap.resources.reaction_smelled
import com.ahmetbozkan.fartmap.resources.reaction_toxic
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The five reactions of a fart (SOCIAL-01) as the design system's reaction row, with their emoji. Tapping the active
 * one removes it, tapping another replaces it. Yours is announced "you reacted" and drawn outlined and tinted, so no
 * meaning rests on color alone. Counts are the
 * parent doc's per-type numbers ([breakdown]), never computed here. Stateless: the route owns [own] and [onToggle].
 */
@Composable
fun ReactionBar(
    own: ReactionType?,
    breakdown: Map<ReactionType, Int>,
    onToggle: (ReactionType) -> Unit,
    modifier: Modifier = Modifier,
    /** Full height: the labeled grid the row grows into (fart-detail screen decision 2). */
    expanded: Boolean = false,
) {
    val items = ReactionType.entries.map { type ->
        ReactionItem(
            emoji = type.emoji(),
            label = stringResource(type.labelRes()),
            count = breakdown[type] ?: 0,
            mine = type == own,
        )
    }
    val toggle: (Int) -> Unit = { onToggle(ReactionType.entries[it]) }
    if (expanded) {
        ReactionGrid(items = items, onToggle = toggle, modifier = modifier)
    } else {
        ReactionRow(items = items, onToggle = toggle, modifier = modifier)
    }
}

private fun ReactionType.labelRes(): StringResource = when (this) {
    ReactionType.DEAD -> Res.string.reaction_dead
    ReactionType.TOXIC -> Res.string.reaction_toxic
    ReactionType.RIP -> Res.string.reaction_rip
    ReactionType.SMELLED -> Res.string.reaction_smelled
    ReactionType.LEGEND -> Res.string.reaction_legend
}

@Preview
@Composable
private fun ReactionBarPreview() = FartMapTheme {
    ReactionBar(
        own = ReactionType.TOXIC,
        breakdown = mapOf(
            ReactionType.DEAD to PREVIEW_DEAD,
            ReactionType.TOXIC to PREVIEW_TOXIC,
            ReactionType.LEGEND to PREVIEW_LEGEND,
        ),
        onToggle = {},
    )
}

private const val PREVIEW_DEAD = 3
private const val PREVIEW_TOXIC = 1
private const val PREVIEW_LEGEND = 7
