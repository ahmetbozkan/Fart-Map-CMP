package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.Spacing

// Single-choice rows and the plain safety notice (fart-detail chunk 4; kit: .c-choice, .c-notice).

private val ChoiceShape = RoundedCornerShape(12.dp)

/**
 * One option of a single-choice list (`c-choice`): the whole row is the radio, with an optional grey [hint] under
 * the [label]. Put the rows in a `Modifier.selectableGroup()` column.
 */
@Composable
fun ChoiceRow(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .background(if (selected) colors.surfaceContainerHigh else Color.Transparent, ChoiceShape)
            .selectable(selected = selected, onClick = onSelect, role = Role.RadioButton)
            .padding(vertical = Spacing.xs, horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        // The row carries the click and the selected state; the radio is decoration for it.
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            if (hint != null) {
                Text(text = hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}

/**
 * Plain help text for a safety moment (`c-notice`): an outlined box, no joke, no link. Read as one node; [icon] is
 * decorative; [outline] marks a failure with the error color. To announce one that appears, put it inside a container
 * that is always composed and is a live region (screen readers announce changes to an existing region, not a region
 * that just appeared).
 */
@Composable
fun Notice(
    text: String,
    modifier: Modifier = Modifier,
    icon: String = NOTICE_ICON,
    outline: Color = MaterialTheme.colorScheme.outline,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainer, ChoiceShape)
            .border(1.dp, outline, ChoiceShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.md - 2.dp)
            .semantics(mergeDescendants = true) { },
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(text = icon, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.clearAndSetSemantics { })
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
    }
}

private const val NOTICE_ICON = "⚠️" // strings-ok: a decorative glyph, not text
