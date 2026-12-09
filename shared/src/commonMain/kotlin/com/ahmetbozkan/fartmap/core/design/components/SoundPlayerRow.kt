package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_pause
import com.ahmetbozkan.fartmap.resources.component_play
import org.jetbrains.compose.resources.stringResource

private val PlayerShape = RoundedCornerShape(14.dp)
private val WaveHeight = 30.dp
private const val UNPLAYED_ALPHA = 0.8f

/**
 * The sound player (`c-player`): play/pause, a waveform whose played part turns primary, and the time.
 * [waveform] holds bar heights 0..1; [progress] is 0..1. Playback itself is the caller's (`core/platform` SoundPlayer).
 */
@Composable
fun SoundPlayerRow(
    playing: Boolean,
    onToggle: () -> Unit,
    waveform: List<Float>,
    progress: Float,
    time: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val played = ComponentMath.playedBars(progress, waveform.size)
    val action = stringResource(if (playing) Res.string.component_pause else Res.string.component_play)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, PlayerShape)
            .border(1.dp, colors.outlineVariant, PlayerShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(Spacing.minTouchTarget)
                .background(colors.secondary, CircleShape)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onToggle)
                .clearAndSetSemantics {
                    contentDescription = action
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(if (playing) "❚❚" else "▶", color = colors.onSecondary, style = MaterialTheme.typography.titleMedium)
        }
        Row(
            modifier = Modifier.weight(1f).height(WaveHeight).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(Spacing.xxs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            waveform.forEachIndexed { index, level ->
                val color = if (index < played) colors.primary else colors.secondary.copy(alpha = UNPLAYED_ALPHA)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(level.coerceIn(0.1f, 1f))
                        .background(color, RoundedCornerShape(2.dp)),
                )
            }
        }
        Text(
            text = time,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = NumericFamily),
            color = colors.onSurfaceVariant,
        )
    }
}
