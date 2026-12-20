package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.LocalReducedMotion
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.soundGlyph
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.log_locked
import com.ahmetbozkan.fartmap.resources.log_sound_hint
import com.ahmetbozkan.fartmap.resources.log_sound_none
import com.ahmetbozkan.fartmap.resources.log_sound_title
import org.jetbrains.compose.resources.stringResource

/**
 * The sound row (log-sheet decision 7) as tiles: "No sound" first, then sounds. Each tile shows the sound's glyph and
 * name; the picked one glows with dancing sound bars. A tap selects and plays it once; a locked one opens the unlock
 * sheet (the ViewModel decides). "All ›" opens the full picker.
 */
@Composable
internal fun SoundRow(state: LogFartState, onAction: (LogFartAction) -> Unit) {
    SheetSection(
        title = stringResource(Res.string.log_sound_title),
        trailing = { AllLink(CosmeticType.SOUND, state, onAction) },
    ) {
        Text(
            text = stringResource(Res.string.log_sound_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            SoundTile(
                name = stringResource(Res.string.log_sound_none),
                glyph = MUTE_GLYPH,
                selected = state.soundId == null,
                locked = false,
                enabled = state.isEditable,
                onClick = { onAction(LogFartAction.SoundSelected(null)) },
            )
            state.sounds.rowOrder().forEach { option ->
                SoundTile(
                    name = option.name,
                    glyph = soundGlyph(option.id),
                    selected = !option.isLocked && option.id == state.soundId,
                    locked = option.isLocked,
                    enabled = state.isEditable,
                    onClick = { onAction(LogFartAction.SoundSelected(option.id)) },
                )
            }
        }
    }
}

@Suppress("LongParameterList") // one tile, every part named
@Composable
private fun SoundTile(
    name: String,
    glyph: String,
    selected: Boolean,
    locked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val description = if (locked) stringResource(Res.string.log_locked, name) else name
    Box(
        modifier = Modifier
            .padding(vertical = Spacing.xs)
            .width(TileWidth)
            .height(TileHeight)
            .then(if (selected) Modifier.neonGlow(colors.primary, TileShape, Glow.sm) else Modifier)
            .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh, TileShape)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant, TileShape)
            .clip(TileShape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = glyph,
                style = TextStyle(fontSize = GLYPH_SP.sp),
                modifier = Modifier.alpha(if (locked) LOCKED_ALPHA else 1f).clearAndSetSemantics {},
            )
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = when {
                    selected -> colors.onPrimaryContainer
                    locked -> colors.onSurfaceVariant
                    else -> colors.onSurface
                },
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = Spacing.xs).clearAndSetSemantics {},
            )
        }
        Box(modifier = Modifier.align(Alignment.TopEnd).padding(Spacing.xs)) {
            when {
                selected -> SoundBars()
                locked -> Badge(LOCK_GLYPH)
                else -> Badge(PLAY_GLYPH)
            }
        }
    }
}

/** A small round corner badge: ▶ on a playable sound, 🔒 on a locked one. Decorative; the tile announces itself. */
@Composable
private fun Badge(glyph: String) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.size(BadgeSize).background(colors.background, CircleShape).clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(text = glyph, style = TextStyle(fontSize = BADGE_SP.sp), color = colors.secondary)
    }
}

/** Three bouncing bars on the picked tile; still bars under reduced motion. Decorative. */
@Composable
private fun SoundBars() {
    val color = MaterialTheme.colorScheme.primary
    val reduced = LocalReducedMotion.current
    val transition = rememberInfiniteTransition()
    Row(
        modifier = Modifier.height(BadgeSize).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(BarGap),
        verticalAlignment = Alignment.Bottom,
    ) {
        BAR_DELAYS_MS.forEachIndexed { index, delay ->
            val fraction = if (reduced) {
                STILL_BARS[index]
            } else {
                transition.animateFloat(
                    initialValue = BAR_MIN,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        tween(BAR_MS, delayMillis = delay, easing = FastOutSlowInEasing),
                        RepeatMode.Reverse,
                    ),
                ).value
            }
            Box(
                modifier = Modifier
                    .width(BarWidth)
                    .fillMaxHeight(fraction)
                    .background(color, RoundedCornerShape(BarWidth / 2)),
            )
        }
    }
}

private val TileWidth = 92.dp
private val TileHeight = 96.dp
private val TileShape = RoundedCornerShape(18.dp)
private val BadgeSize = 18.dp
private val BarWidth = 3.dp
private val BarGap = 2.dp
private const val GLYPH_SP = 30f
private const val BADGE_SP = 9f
private const val LOCKED_ALPHA = 0.45f
private const val BAR_MS = 380
private const val BAR_MIN = 0.3f
private val BAR_DELAYS_MS = listOf(0, 120, 240)
private val STILL_BARS = listOf(0.5f, 1f, 0.7f)
private const val PLAY_GLYPH = "▶" // strings-ok: a glyph, not text
private const val LOCK_GLYPH = "🔒" // strings-ok: a glyph, not text
private const val MUTE_GLYPH = "🔇" // strings-ok: a glyph, not text
