package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.Motion
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Press
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.motionAware
import com.ahmetbozkan.fartmap.core.design.neonGlow

/** The look of a [FartButton]. One [Primary] per screen; [Destructive] is never the primary action. */
enum class ButtonVariant { Primary, Secondary, Tonal, Text, Destructive }

/** [Regular] is 48 dp high (56 dp for primary); [Small] is for inline actions like Follow. */
enum class ButtonSize { Regular, Small }

private const val DISABLED_ALPHA = 0.38f
private val PrimaryHeight = 56.dp
private val SmallHeight = 36.dp
private val SpinnerSize = 18.dp

/**
 * The app's button (`c-btn`). Primary is the neon pill with display caps and the md glow; it springs on press (still
 * when reduced motion is on). [loading] shows a spinner, keeps the label and blocks clicks. [leadingIcon] is for a
 * brand mark that can't be a glyph; it wins over [leading].
 */
@Composable
fun FartButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: ButtonVariant = ButtonVariant.Primary,
    size: ButtonSize = ButtonSize.Regular,
    enabled: Boolean = true,
    loading: Boolean = false,
    leading: String? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Press feedback: a ripple in the content color (dark on the neon pill) plus a springy shrink; the shrink is off
    // under reduced motion, the ripple stays.
    val pressedScale = if (FartMap.reducedMotion) 1f else Press.SCALE
    val scale by animateFloatAsState(if (pressed) pressedScale else 1f, motionAware(Motion.tapSpring()))
    val primary = variant == ButtonVariant.Primary
    val look = buttonLook(variant)
    val active = enabled && !loading
    val label = if (primary && size == ButtonSize.Regular) text.displayCaps() else text
    val style = buttonStyle(primary, size)
    Row(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .scale(scale)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .then(if (primary && enabled) Modifier.neonGlow(colors.primary, PillShape, Glow.md) else Modifier)
            .heightIn(min = buttonMinHeight(primary, size))
            .background(look.container, PillShape)
            .then(look.border?.let { Modifier.border(it, PillShape) } ?: Modifier)
            .clip(PillShape)
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = look.content),
                enabled = active,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = if (variant == ButtonVariant.Text) Spacing.md else Spacing.xl),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides look.content) {
            ButtonLead(loading, leadingIcon, leading, style)
            // Large text wraps: keep the lines centered and off the pill's edge.
            Text(
                text = label,
                style = style,
                color = look.content,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(vertical = Spacing.xs),
            )
        }
    }
}

@Composable
private fun ButtonLead(loading: Boolean, icon: (@Composable () -> Unit)?, glyph: String?, style: TextStyle) {
    when {
        loading -> CircularProgressIndicator(
            modifier = Modifier.size(SpinnerSize),
            color = LocalContentColor.current,
            strokeWidth = 2.dp,
        )
        icon != null -> icon()
        glyph != null -> Text(glyph, style = style)
    }
}

private class ButtonLook(val container: Color, val content: Color, val border: BorderStroke?)

@Composable
private fun buttonLook(variant: ButtonVariant): ButtonLook {
    val colors = MaterialTheme.colorScheme
    return when (variant) {
        ButtonVariant.Primary -> ButtonLook(colors.primary, colors.onPrimary, null)
        ButtonVariant.Secondary -> ButtonLook(Color.Transparent, colors.onSurface, BorderStroke(1.dp, colors.outline))
        ButtonVariant.Tonal -> ButtonLook(
            colors.surfaceContainerHigh,
            colors.onSurface,
            BorderStroke(1.dp, colors.outlineVariant)
        )
        ButtonVariant.Text -> ButtonLook(Color.Transparent, colors.primary, null)
        ButtonVariant.Destructive -> ButtonLook(Color.Transparent, colors.error, BorderStroke(1.dp, colors.error))
    }
}

@Composable
private fun buttonStyle(primary: Boolean, size: ButtonSize): TextStyle = when {
    size == ButtonSize.Small -> MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
    primary -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
    else -> MaterialTheme.typography.labelLarge
}

private fun buttonMinHeight(primary: Boolean, size: ButtonSize): Dp = when {
    size == ButtonSize.Small -> SmallHeight
    primary -> PrimaryHeight
    else -> Spacing.minTouchTarget
}

/**
 * A round 48 dp icon button (`c-iconbtn`). [glass] is the translucent variant that floats over the map.
 * [contentDescription] is required: an icon alone says nothing to a screen reader.
 */
@Composable
fun FartIconButton(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glass: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (glass) colors.surface.copy(alpha = GLASS_ALPHA) else colors.surfaceContainerHigh
    Box(
        modifier = modifier
            .size(Spacing.minTouchTarget)
            .background(container, CircleShape)
            .border(1.dp, colors.outlineVariant, CircleShape)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        val content = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = DISABLED_ICON_ALPHA)
        Text(icon, style = MaterialTheme.typography.titleMedium, color = content)
    }
}

/** Opacity of surfaces that float over the map. */
internal const val GLASS_ALPHA = 0.88f
private const val DISABLED_ICON_ALPHA = 0.38f
