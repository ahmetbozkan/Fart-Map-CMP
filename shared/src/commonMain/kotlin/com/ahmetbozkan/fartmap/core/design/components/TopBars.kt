package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_back
import com.ahmetbozkan.fartmap.resources.component_hud_description
import com.ahmetbozkan.fartmap.resources.component_hud_description_total
import com.ahmetbozkan.fartmap.resources.component_live
import com.ahmetbozkan.fartmap.resources.component_settings
import org.jetbrains.compose.resources.stringResource

private val LiveDot = 7.dp
private val LiveHeight = 36.dp

/**
 * The map's HUD (`c-hud`): avatar with streak and total on the left, LIVE and settings on the right. It floats over
 * the map, so its pieces use the translucent glass surface. [streak] and [total] are display-ready strings; a null
 * [streak] hides it (no server-kept streak yet). With [onAvatar] the left pill is a button (the map opens Profile).
 */
@Composable
fun MapHudBar(
    avatar: AvatarArt,
    streak: String?,
    total: String,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
    live: Boolean = true,
    onAvatar: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val numeric = MaterialTheme.typography.labelLarge.copy(fontFamily = NumericFamily, fontWeight = FontWeight.Bold)
    val description = if (streak == null) {
        stringResource(Res.string.component_hud_description_total, total)
    } else {
        stringResource(Res.string.component_hud_description, streak, total)
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = Spacing.minTouchTarget)
                .background(colors.surface.copy(alpha = GLASS_ALPHA), PillShape)
                .border(1.dp, colors.outlineVariant, PillShape)
                .then(
                    if (onAvatar != null) {
                        Modifier.clip(PillShape).clickable(role = Role.Button, onClick = onAvatar)
                    } else {
                        Modifier
                    },
                )
                .padding(start = Spacing.xs + 2.dp, end = Spacing.md + 2.dp)
                .clearAndSetSemantics {
                    contentDescription = description
                    if (onAvatar != null) role = Role.Button
                },
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(content = avatar, size = AvatarScale.Small)
            if (streak != null) Text("🔥 $streak", style = numeric, color = colors.onSurface)
            Text("💨 $total", style = numeric, color = colors.primary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            if (live) LiveIndicator()
            FartIconButton(
                icon = "⚙",
                contentDescription = stringResource(Res.string.component_settings),
                onClick = onSettings,
                glass = true,
            )
        }
    }
}

@Composable
private fun LiveIndicator(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .heightIn(min = LiveHeight)
            .background(colors.surface.copy(alpha = GLASS_ALPHA), PillShape)
            .border(1.dp, colors.outlineVariant, PillShape)
            .padding(horizontal = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(
                LiveDot
            ).neonGlow(colors.primary, CircleShape, Glow.sm).background(colors.primary, CircleShape),
        )
        Text(
            text = stringResource(Res.string.component_live),
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily, fontWeight = FontWeight.Bold),
            color = colors.onSurface,
        )
    }
}

/** The standard top bar (`c-topbar`) for screens other than the map: back, a caps title, trailing actions. */
@Composable
fun FartTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = Spacing.topBarHeight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            FartIconButton(icon = "←", contentDescription = stringResource(Res.string.component_back), onClick = onBack)
        }
        Text(
            text = title.displayCaps(),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() },
            maxLines = 1,
        )
        actions()
    }
}
