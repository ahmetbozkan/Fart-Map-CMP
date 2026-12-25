package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.DetailStatCard
import com.ahmetbozkan.fartmap.core.design.components.FlavorDots
import com.ahmetbozkan.fartmap.core.design.components.IntensityGauge
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_play
import com.ahmetbozkan.fartmap.resources.fart_detail_appeal
import com.ahmetbozkan.fartmap.resources.fart_detail_appeal_missing
import com.ahmetbozkan.fartmap.resources.fart_detail_area
import com.ahmetbozkan.fartmap.resources.fart_detail_area_km
import com.ahmetbozkan.fartmap.resources.fart_detail_area_official
import com.ahmetbozkan.fartmap.resources.fart_detail_area_under_km
import com.ahmetbozkan.fartmap.resources.fart_detail_flavor_a11y
import com.ahmetbozkan.fartmap.resources.fart_detail_flavor_label
import com.ahmetbozkan.fartmap.resources.fart_detail_flavor_level
import com.ahmetbozkan.fartmap.resources.fart_detail_hidden_body
import com.ahmetbozkan.fartmap.resources.fart_detail_hidden_filter
import com.ahmetbozkan.fartmap.resources.fart_detail_hidden_title
import com.ahmetbozkan.fartmap.resources.fart_detail_intensity_a11y
import com.ahmetbozkan.fartmap.resources.fart_detail_intensity_label
import com.ahmetbozkan.fartmap.resources.fart_detail_intensity_percent
import com.ahmetbozkan.fartmap.resources.fart_detail_sound_store
import com.ahmetbozkan.fartmap.resources.fart_intensity_rattler
import com.ahmetbozkan.fartmap.resources.fart_intensity_rumble
import com.ahmetbozkan.fartmap.resources.fart_intensity_toot
import com.ahmetbozkan.fartmap.resources.fart_intensity_whisper
import com.ahmetbozkan.fartmap.resources.fart_intensity_window_shaker
import com.ahmetbozkan.fartmap.resources.map_detail_play_sound
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The fart detail below the preview part, at full height (`screens/fart-detail.md`): the Flavor and Intensity cards
 * (not for officials), the sound card, the labeled reaction grid, [Share] on your own fart and the coarse area
 * footer. Report, block and delete live only in the ⋯ menu above.
 */
@Composable
internal fun FartDetailFull(
    content: FartDetailContent,
    sound: SoundLabel,
    own: ReactionType?,
    reactionBreakdown: Map<ReactionType, Int>,
    actions: FartSheetActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        if (!content.isOfficial) StatCards(content)
        if (content.hasSound) SoundCard(sound = sound, actions = actions)
        ReactionBar(own = own, breakdown = reactionBreakdown, onToggle = actions.onReaction, expanded = true)
        actions.onShare?.let { share -> ShareButton(onClick = share, modifier = Modifier.fillMaxWidth()) }
        AreaFooter(content)
    }
}

@Composable
private fun StatCards(content: FartDetailContent) {
    val flavor = stringResource(flavorName(content.flavorLevel))
    val word = stringResource(content.intensityWord.label())
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md - 2.dp)) {
        DetailStatCard(
            label = stringResource(Res.string.fart_detail_flavor_label),
            value = flavor,
            detail = stringResource(Res.string.fart_detail_flavor_level, content.flavorLevel),
            description = stringResource(Res.string.fart_detail_flavor_a11y, flavor, content.flavorLevel),
            modifier = Modifier.weight(1f),
        ) {
            FlavorDots(step = content.flavorLevel)
        }
        DetailStatCard(
            label = stringResource(Res.string.fart_detail_intensity_label),
            value = word,
            detail = stringResource(Res.string.fart_detail_intensity_percent, content.intensityPercent),
            description = stringResource(Res.string.fart_detail_intensity_a11y, content.intensityPercent, word),
            modifier = Modifier.weight(1f),
        ) {
            IntensityGauge(percent = content.intensityPercent)
        }
    }
}

/**
 * ▶ with the sound's catalog name ("Hear it rip" until the catalog loads), and "In the Store ›" only for a paid sound
 * the viewer doesn't own on someone else's fart (decision 5). The tag opens the Store tab: no popup, no prompt.
 */
@Composable
private fun SoundCard(sound: SoundLabel, actions: FartSheetActions) {
    val colors = MaterialTheme.colorScheme
    val play = stringResource(Res.string.component_play)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, CardShape)
            .border(1.dp, colors.outlineVariant, CardShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(Spacing.minTouchTarget)
                .background(colors.secondary, CircleShape)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = actions.onPlaySound)
                .clearAndSetSemantics {
                    contentDescription = play
                    role = Role.Button
                },
            contentAlignment = Alignment.Center,
        ) {
            Text(PLAY_GLYPH, color = colors.onSecondary, style = MaterialTheme.typography.titleMedium)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sound.name ?: stringResource(Res.string.map_detail_play_sound),
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Wave()
        }
        if (sound.storeTag) {
            TextButton(onClick = actions.onOpenStore, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                Text(
                    text = stringResource(Res.string.fart_detail_sound_store),
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.primary,
                )
            }
        }
    }
}

/** A small decorative waveform under the sound's name; hidden from screen readers. */
@Composable
private fun Wave() {
    val color = MaterialTheme.colorScheme.secondary
    Row(
        modifier = Modifier.fillMaxWidth().height(WaveHeight).padding(top = Spacing.xs).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WAVE_LEVELS.forEach { level ->
            Box(Modifier.weight(1f).fillMaxHeight(level).background(color, RoundedCornerShape(2.dp)))
        }
    }
}

/** The coarse area line, the same for everyone, author included (decision 6). */
@Composable
private fun AreaFooter(content: FartDetailContent) {
    val text = when {
        content.isOfficial -> stringResource(Res.string.fart_detail_area_official)
        else -> when (val distance = content.distance) {
            null -> stringResource(Res.string.fart_detail_area)
            DistanceBucket.UnderOneKm -> stringResource(Res.string.fart_detail_area_under_km)
            is DistanceBucket.Km -> pluralStringResource(Res.plurals.fart_detail_area_km, distance.km, distance.km)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** On the author's own fart after 3 reports (decision 8): calm, at both heights. */
@Composable
internal fun HiddenBanner(modifier: Modifier = Modifier, byFilter: Boolean = false, appeal: FartAppeal? = null) {
    val gold = FartMap.semantic.official
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(gold.copy(alpha = BANNER_TINT_ALPHA), BannerShape)
            .border(1.dp, gold.copy(alpha = BANNER_BORDER_ALPHA), BannerShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm + 2.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(HIDDEN_GLYPH, style = MaterialTheme.typography.titleMedium) // strings-ok: decorative emoji
        if (byFilter) {
            Text(
                text = stringResource(Res.string.fart_detail_hidden_filter),
                style = MaterialTheme.typography.bodyMedium,
            )
        } else {
            Column {
                Text(
                    text = stringResource(Res.string.fart_detail_hidden_title),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                )
                Text(
                    text = stringResource(Res.string.fart_detail_hidden_body),
                    style = MaterialTheme.typography.bodyMedium,
                )
                appeal?.let { AppealLink(it) }
            }
        }
    }
}

/** In dev without a support address it is only marked, not tappable. */
@Composable
private fun AppealLink(appeal: FartAppeal) = Text(
    text = stringResource(
        if (appeal.isMissing) Res.string.fart_detail_appeal_missing else Res.string.fart_detail_appeal,
    ),
    style = MaterialTheme.typography.labelLarge,
    color = if (appeal.isMissing) FartMap.semantic.warning else MaterialTheme.colorScheme.primary,
    modifier = Modifier
        .clickable(enabled = !appeal.isMissing, role = Role.Button, onClick = appeal.onAsk)
        .heightIn(min = Spacing.minTouchTarget)
        .wrapContentHeight(),
)

/** The word's string, shared with the log sheet's intensity header. */
internal fun IntensityWord.label(): StringResource = when (this) {
    IntensityWord.WHISPER -> Res.string.fart_intensity_whisper
    IntensityWord.TOOT -> Res.string.fart_intensity_toot
    IntensityWord.RUMBLE -> Res.string.fart_intensity_rumble
    IntensityWord.RATTLER -> Res.string.fart_intensity_rattler
    IntensityWord.WINDOW_SHAKER -> Res.string.fart_intensity_window_shaker
}

private val CardShape = RoundedCornerShape(14.dp)
private val BannerShape = RoundedCornerShape(12.dp)
private val WaveHeight = 22.dp
private const val BANNER_TINT_ALPHA = 0.08f
private const val BANNER_BORDER_ALPHA = 0.45f
private const val PLAY_GLYPH = "▶"
private const val HIDDEN_GLYPH = "🙈"

@Suppress("MagicNumber") // a fixed decorative shape
private val WAVE_LEVELS =
    listOf(0.3f, 0.55f, 0.85f, 0.45f, 1f, 0.7f, 0.35f, 0.75f, 0.95f, 0.6f, 0.4f, 0.9f, 0.55f, 0.3f)
