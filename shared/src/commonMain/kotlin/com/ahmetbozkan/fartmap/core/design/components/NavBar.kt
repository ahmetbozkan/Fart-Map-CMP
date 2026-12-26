package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.ComponentSize
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.Motion
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Press
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.motionAware
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_log_fart_description
import com.ahmetbozkan.fartmap.resources.component_log_fart_label
import com.ahmetbozkan.fartmap.resources.component_nudge_dismiss
import com.ahmetbozkan.fartmap.resources.component_nudge_text
import com.ahmetbozkan.fartmap.resources.component_position
import com.ahmetbozkan.fartmap.resources.component_selected
import com.ahmetbozkan.fartmap.resources.first_map_hint
import org.jetbrains.compose.resources.stringResource

private const val UNSELECTED_ICON_ALPHA = 0.7f
private const val BREATHE_SCALE = 1.06f
private const val GLOW_MIN = 0.45f
private const val GLOW_MAX = 0.9f
private const val RIPPLE_SCALE = 1.9f
private const val RIPPLE_START_ALPHA = 0.7f
private val BadgeDot = 8.dp

// The press pill behind a tab icon (Material 3 navigation bar indicator size).
private val TabPressWidth = 64.dp
private val TabPressHeight = 32.dp
private val FabBorder = 4.dp
private val NudgeShape = RoundedCornerShape(14.dp)

/**
 * The bottom bar (`c-navbar`, ADR-0031): two tabs, the docked [centerAction] (the 💨 [LogFartAction]), two tabs.
 * [items] must hold four tabs; the shell owns their labels and routes. Tabs are announced with "x of 4".
 */
@Composable
fun FartNavBar(
    items: List<NavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    centerAction: @Composable () -> Unit = {},
) {
    require(items.size == TAB_COUNT) { "FartNavBar takes $TAB_COUNT tabs around the center action" }
    val colors = MaterialTheme.colorScheme
    // The 💨 action rises above the bar, so the bar reserves that room on top (transparent, so the map shows through)
    // and the action sits inside these bounds, where it still receives taps.
    Box(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = ComponentSize.fabDockOffset)
                .background(colors.surfaceContainerLowest),
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            NavTabs(items = items, selectedIndex = selectedIndex, onSelect = onSelect)
        }
        Box(modifier = Modifier.align(Alignment.TopCenter)) { centerAction() }
    }
}

@Composable
private fun NavTabs(items: List<NavItem>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .height(ComponentSize.tabBarHeight)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { index, item ->
            if (index == TAB_COUNT / 2) Spacer(Modifier.weight(1f))
            NavTab(
                item = item,
                selected = index == selectedIndex,
                position = ComponentMath.position(index, items.size),
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private const val TAB_COUNT = 4

@Composable
private fun NavTab(
    item: NavItem,
    selected: Boolean,
    position: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.primary else colors.onSurfaceVariant
    val positionText = stringResource(Res.string.component_position, position, TAB_COUNT)
    val selectedText = stringResource(Res.string.component_selected)
    val state = localizedList(
        listOfNotNull(if (selected) selectedText else null, positionText, item.badgeDescription.takeIf { item.badge }),
    )
    // The whole cell takes the tap, but the press shows as a rounded pill behind the icon (owner test: a full-cell
    // square ripple read as a glitch).
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .heightIn(min = Spacing.minTouchTarget)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .semantics { stateDescription = state },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(width = TabPressWidth, height = TabPressHeight)
                .clip(PillShape)
                .indication(interaction, ripple()),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = item.icon,
                style = TextStyle(fontSize = 22.sp),
                modifier = Modifier.alpha(if (selected) 1f else UNSELECTED_ICON_ALPHA),
            )
            if (item.badge) {
                Box(
                    Modifier.align(
                        Alignment.TopEnd
                    ).offset(4.dp, (-2).dp).size(BadgeDot).background(colors.error, CircleShape),
                )
            }
        }
        Text(
            text = item.label,
            style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.SemiBold, fontSize = 11.sp),
            color = tint,
            maxLines = 1,
        )
    }
}

/**
 * The docked 💨 center action (`c-logfart`, ADR-0031): a 70 dp neon button that rises 34 dp above the bar, breathes
 * (glow and a slight scale) and sends out two ripple rings, with the "FART" label under it. It opens Log a fart; it's
 * not a tab. Under reduced motion it sits still with a steady glow.
 */
@Composable
fun LogFartAction(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val reduced = FartMap.reducedMotion
    val description = stringResource(Res.string.component_log_fart_description)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed && !reduced) Press.SCALE else 1f, motionAware(Motion.tapSpring()))
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            // Animated values are read only in graphicsLayer, so the pulse redraws without recomposing; under reduced
            // motion no transition runs at all and the glow holds steady.
            if (!reduced) Ripples()
            val breath = breathState(reduced)
            Box(
                Modifier
                    .size(ComponentSize.fab)
                    .graphicsLayer {
                        val s = 1f + (BREATHE_SCALE - 1f) * breath.value
                        scaleX = s
                        scaleY = s
                        alpha = GLOW_MIN / GLOW_MAX + (1f - GLOW_MIN / GLOW_MAX) * breath.value
                        // A plain alpha layer would cut the glow off at the button's square bounds (owner test).
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .neonGlow(colors.primary, CircleShape, radius = Glow.md, alpha = GLOW_MAX),
            )
            Box(
                modifier = Modifier
                    .size(ComponentSize.fab)
                    .graphicsLayer {
                        val s = (1f + (BREATHE_SCALE - 1f) * breath.value) * press
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(colors.primary, CircleShape)
                    .border(FabBorder, colors.surfaceContainerLowest, CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = ripple(color = colors.onPrimary),
                        role = Role.Button,
                        onClick = onClick,
                    )
                    .clearAndSetSemantics {
                        contentDescription = description
                        role = Role.Button
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text("💨", style = TextStyle(fontSize = 32.sp))
            }
        }
        Text(
            text = stringResource(Res.string.component_log_fart_label).displayCaps(),
            style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp),
            color = colors.primary,
            modifier = Modifier.padding(top = 3.dp).clearAndSetSemantics {},
        )
    }
}

@Composable
private fun Ripples(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition()
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        RippleRing(transition = transition, delayMs = 0)
        RippleRing(transition = transition, delayMs = Motion.RIPPLE_MS / 2)
    }
}

/** The 💨 breath, 0..1 and back; a constant 0 under reduced motion. */
@Composable
private fun breathState(reduced: Boolean): State<Float> = if (reduced) {
    remember { mutableFloatStateOf(0f) }
} else {
    rememberInfiniteTransition().animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(Motion.GLOW_PULSE_MS / 2, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
    )
}

@Composable
private fun RippleRing(
    transition: androidx.compose.animation.core.InfiniteTransition,
    delayMs: Int,
    modifier: Modifier = Modifier,
) {
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.RIPPLE_MS, easing = LinearEasing),
            initialStartOffset = StartOffset(delayMs),
        ),
    )
    val ring = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .size(ComponentSize.fab)
            .graphicsLayer {
                val s = 1f + (RIPPLE_SCALE - 1f) * progress
                scaleX = s
                scaleY = s
                alpha = RIPPLE_START_ALPHA * (1f - progress)
            }
            .border(2.dp, ring, CircleShape),
    )
}

/**
 * The idle nudge (`c-nudge`, ADR-0031): "Pressure building? 💨" above the 💨 button. The caller shows it after
 * [Motion.idleNudgeDelay] idle on the map, at most once per session, and hides it on [onDismiss]. It never blocks.
 */
@Composable
fun IdleNudgeBubble(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    NudgeBubble(PaddingValues(start = Spacing.md, end = Spacing.xs), modifier.padding(horizontal = Spacing.lg)) {
        NudgeText(stringResource(Res.string.component_nudge_text), Modifier.weight(1f, fill = false))
        val dismiss = stringResource(Res.string.component_nudge_dismiss)
        Box(
            modifier = Modifier
                .size(Spacing.minTouchTarget)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onDismiss)
                .clearAndSetSemantics {
                    contentDescription = dismiss
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The first-time hint above 💨 (`09-first-run/screens/first-map.md`), in the nudge's look but without a ✕: the caller
 * takes it away on any touch, which it never blocks.
 */
@Composable
fun LogHintBubble(modifier: Modifier = Modifier) {
    NudgeBubble(
        modifier = modifier
            .padding(horizontal = Spacing.lg)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        padding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.md),
    ) {
        NudgeText(stringResource(Res.string.first_map_hint))
    }
}

@Composable
private fun NudgeText(text: String, modifier: Modifier = Modifier) = Text(
    text = text,
    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
    color = MaterialTheme.colorScheme.onSurface,
    textAlign = TextAlign.Center,
    modifier = modifier,
)

@Composable
private fun NudgeBubble(
    padding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val reduced = FartMap.reducedMotion
    val bob: State<Float> = if (reduced) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition().animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(BOB_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        )
    }
    Row(
        modifier = modifier
            .graphicsLayer { translationY = -BOB_PX * bob.value * density }
            .neonGlow(colors.primary, NudgeShape, Glow.sm)
            .background(colors.surface, NudgeShape)
            .border(1.dp, colors.primary, NudgeShape)
            .padding(padding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Preview
@Composable
internal fun LogHintPreview() = FartMapTheme { LogHintBubble() }

private const val BOB_MS = 900
private const val BOB_PX = 5f
