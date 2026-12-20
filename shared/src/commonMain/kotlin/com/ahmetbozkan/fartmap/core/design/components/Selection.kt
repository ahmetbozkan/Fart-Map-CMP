package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.glowSafeAlpha
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_position
import com.ahmetbozkan.fartmap.resources.component_selected
import org.jetbrains.compose.resources.stringResource

private const val DISABLED_ALPHA = 0.38f
private val ChipHeight = 36.dp

/**
 * A filter/choice chip (`c-chip`). Selected is tinted, outlined in primary, bolder and glows small, so the state
 * doesn't rest on color alone, and it's announced as selected.
 */
@Composable
fun FartChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: String? = null,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (selected) colors.primaryContainer else colors.surfaceContainerHigh
    val borderColor = if (selected) colors.primary else colors.outlineVariant
    val content = if (selected) colors.onPrimaryContainer else colors.onSurface
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .glowSafeAlpha(if (enabled) 1f else DISABLED_ALPHA)
            .then(if (selected) Modifier.neonGlow(colors.primary, PillShape, Glow.sm) else Modifier)
            .heightIn(min = ChipHeight)
            .background(container, PillShape)
            .border(1.dp, borderColor, PillShape)
            .clip(PillShape)
            .selectable(selected = selected, enabled = enabled, role = Role.Checkbox, onClick = onClick)
            .padding(horizontal = Spacing.md + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val weight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold
        if (leading != null) Text(leading, style = MaterialTheme.typography.labelLarge)
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = weight),
            color = content,
            maxLines = 1
        )
    }
}

/**
 * A pill-shaped segmented control (`c-seg`): My Farts / Friends / Global on the map, later the Profile tabs. Each
 * option is a tab announced with its "x of n" position.
 */
@Composable
fun SegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .background(colors.surface.copy(alpha = GLASS_ALPHA), PillShape)
            .border(1.dp, colors.outlineVariant, PillShape)
            .padding(Spacing.xs)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val position = stringResource(
                Res.string.component_position,
                ComponentMath.position(index, options.size),
                options.size,
            )
            val selectedText = stringResource(Res.string.component_selected)
            val state = if (selected) withState(selectedText, position) else position
            Box(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .heightIn(min = ComponentSize.segmentedHeight)
                    .then(if (selected) Modifier.neonGlow(colors.primary, PillShape, Glow.sm) else Modifier)
                    .background(if (selected) colors.primary else colors.surface.copy(alpha = 0f), PillShape)
                    .clip(PillShape)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(index) })
                    .semantics { stateDescription = state }
                    .padding(horizontal = Spacing.sm),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                    ),
                    color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
