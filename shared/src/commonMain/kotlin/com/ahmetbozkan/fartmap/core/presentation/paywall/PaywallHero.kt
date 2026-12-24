package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

private val PARADE_STEP = 3.seconds
private const val PARADE_SIZE = 5

/** Some of what's inside, moving up slowly; still under reduced motion. Decorative. */
@Composable
internal fun AvatarParade(avatarIds: List<String>, modifier: Modifier = Modifier) {
    var first by remember { mutableIntStateOf(0) }
    val isStill = FartMap.reducedMotion || avatarIds.size <= PARADE_SIZE
    LaunchedEffect(isStill) {
        while (!isStill) {
            delay(PARADE_STEP)
            first++
        }
    }
    Crossfade(targetState = first, modifier = modifier.clearAndSetSemantics { }) { start ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            repeat(PARADE_SIZE) { slot ->
                val isMiddle = slot == PARADE_SIZE / 2
                val id = avatarIds.takeIf { it.isNotEmpty() }?.let { it[(start + slot) % it.size] }
                Avatar(
                    content = avatarGlyph(id),
                    size = if (isMiddle) AvatarScale.Large else AvatarScale.Card,
                    selected = isMiddle,
                )
            }
        }
    }
}

/** The user as others see them now: avatar, name and the new badge. */
@Composable
internal fun ThanksHeader(state: PaywallState) = Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
    modifier = Modifier.fillMaxWidth().padding(top = Spacing.xxl),
) {
    Avatar(
        content = avatarGlyph(state.avatarId),
        size = AvatarScale.Large,
        selected = true,
        modifier = Modifier.clearAndSetSemantics { },
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        state.displayName?.let { Text(it, style = MaterialTheme.typography.titleLarge) }
        Badge()
    }
}
