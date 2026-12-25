package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.SectionHeader
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val RowMinHeight = 52.dp
private const val DISABLED_ALPHA = 0.38f
private const val ARROW = "›" // strings-ok: a decorative glyph, not text

@Composable
internal fun GroupTitle(title: StringResource) =
    SectionHeader(stringResource(title), modifier = Modifier.padding(top = Spacing.lg, bottom = Spacing.sm))

@Composable
internal fun SettingsPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier = modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .background(MaterialTheme.colorScheme.surfaceContainer),
    content = content,
)

@Composable
internal fun RowDivider() = HorizontalDivider(
    modifier = Modifier.padding(horizontal = Spacing.lg),
    color = MaterialTheme.colorScheme.outlineVariant,
)

/** One line of a panel: a [title] with an optional explanation, and whatever sits at its [end]. */
@Composable
internal fun SettingsRow(
    modifier: Modifier = Modifier,
    title: String? = null,
    body: String? = null,
    color: Color = MaterialTheme.colorScheme.onSurface,
    end: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RowMinHeight)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (title != null) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = color)
                if (body != null) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = Spacing.xxs),
                    )
                }
            }
        }
        end()
    }
}

/** The whole row is the button. While [running] it shows a spinner instead of its arrow. */
@Composable
internal fun LinkRow(
    title: String,
    enabled: Boolean,
    onClick: () -> Unit,
    body: String? = null,
    running: Boolean = false,
    hasArrow: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
) = SettingsRow(
    title = title,
    body = body,
    color = color,
    modifier = Modifier
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .alpha(if (enabled || running) 1f else DISABLED_ALPHA),
) {
    if (running) {
        CircularProgressIndicator(strokeWidth = Spacing.xxs, modifier = Modifier.size(Spacing.xl))
    } else if (hasArrow) {
        Text(
            text = ARROW,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics { },
        )
    }
}

/** The whole row toggles and is announced as a switch. */
@Composable
internal fun SwitchRow(
    title: StringResource,
    body: StringResource,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) = SettingsRow(
    title = stringResource(title),
    body = stringResource(body),
    modifier = Modifier
        .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
        .alpha(if (enabled) 1f else DISABLED_ALPHA),
) {
    Switch(checked = checked, onCheckedChange = null)
}
