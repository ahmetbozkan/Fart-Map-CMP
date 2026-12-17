package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FlavorBadge
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.presentation.fart.IntensityWord
import com.ahmetbozkan.fartmap.core.presentation.fart.agoText
import com.ahmetbozkan.fartmap.core.presentation.fart.fartAge
import com.ahmetbozkan.fartmap.core.presentation.fart.label
import com.ahmetbozkan.fartmap.core.presentation.fart.visibilityLabel
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.profile_history_empty_action
import com.ahmetbozkan.fartmap.resources.profile_history_empty_body
import com.ahmetbozkan.fartmap.resources.profile_history_empty_title
import com.ahmetbozkan.fartmap.resources.profile_history_hidden
import com.ahmetbozkan.fartmap.resources.profile_history_hidden_description
import com.ahmetbozkan.fartmap.resources.profile_history_meta
import com.ahmetbozkan.fartmap.resources.profile_history_no_reactions
import com.ahmetbozkan.fartmap.resources.profile_history_open
import com.ahmetbozkan.fartmap.resources.profile_history_posting
import com.ahmetbozkan.fartmap.resources.profile_history_reactions
import com.ahmetbozkan.fartmap.resources.state_retry
import com.ahmetbozkan.fartmap.resources.user_friends_description
import com.ahmetbozkan.fartmap.resources.user_friends_tag
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private const val PENDING_ALPHA = 0.6f
private const val PERCENT = 100
private const val HIDDEN_TINT_ALPHA = 0.6f
private const val REACTION_GLYPH = "😵"
private const val NO_REACTIONS_GLYPH = "—"

/**
 * One fart of "My farts" (screen decision 7): avatar · flavor · visibility · badges, the story on one line, then
 * intensity and age, with the reaction count at the end. No location at all. A tap opens it on the Map tab.
 * [theirs]: a row of someone else's "Their farts" (other-profiles screen decision 7): no visibility tag and no
 * badges, only a "Friends" tag on a followers-only fart.
 */
@Composable
internal fun HistoryRow(
    fart: MapFart,
    nowEpochMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    theirs: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val meta = metaText(fart, nowEpochMs)
    val description = if (theirs) theirRowDescription(fart, meta) else rowDescription(fart, meta)
    val openLabel = stringResource(Res.string.profile_history_open)
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
                .clickable(role = Role.Button, onClickLabel = openLabel, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description }
                .alpha(if (fart.isPending) PENDING_ALPHA else 1f)
                .padding(vertical = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            verticalAlignment = Alignment.Top,
        ) {
            Avatar(content = avatarGlyph(fart.avatarId), size = AvatarScale.Small)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                if (theirs) TheirRowTags(fart) else RowTags(fart)
                fart.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(text = meta, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Text(
                text = reactionGlyphText(fart.reactionCount),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = NumericFamily),
            )
        }
        HorizontalDivider(color = colors.outlineVariant)
    }
}

// strings-ok: a glyph and a number, the screen reader gets the full plural from rowDescription
private fun reactionGlyphText(count: Int): String = if (count > 0) "$REACTION_GLYPH $count" else NO_REACTIONS_GLYPH

/** Intensity word and percent, then the age ("Rattler 72% · 2 hours ago"). */
@Composable
private fun metaText(fart: MapFart, nowEpochMs: Long): String {
    val percent = (fart.intensity * PERCENT).roundToInt().coerceIn(0, PERCENT)
    val word = stringResource(IntensityWord.of(percent).label())
    return stringResource(
        Res.string.profile_history_meta,
        word,
        percent,
        fartAge(nowEpochMs, fart.timestampEpochMs).agoText()
    )
}

/** The whole row for screen readers: flavor, visibility, badges, story, meta, reactions. */
@Composable
private fun rowDescription(fart: MapFart, meta: String): String {
    val reactions = if (fart.reactionCount > 0) {
        pluralStringResource(Res.plurals.profile_history_reactions, fart.reactionCount, fart.reactionCount)
    } else {
        stringResource(Res.string.profile_history_no_reactions)
    }
    return listOfNotNull(
        stringResource(flavorName(fart.flavorLevel)),
        stringResource(visibilityLabel(fart.visibility)),
        if (fart.isHidden) stringResource(Res.string.profile_history_hidden_description) else null,
        if (fart.isPending) stringResource(Res.string.profile_history_posting) else null,
        fart.description,
        meta,
        reactions,
    ).joinToString(separator = ". ") // strings-ok: screen-reader sentence break, not visible text
}

/** Someone else's row for screen readers: flavor, "Friends only" when it is, story, meta, reactions. */
@Composable
private fun theirRowDescription(fart: MapFart, meta: String): String {
    val reactions = if (fart.reactionCount > 0) {
        pluralStringResource(Res.plurals.profile_history_reactions, fart.reactionCount, fart.reactionCount)
    } else {
        stringResource(Res.string.profile_history_no_reactions)
    }
    return listOfNotNull(
        stringResource(flavorName(fart.flavorLevel)),
        if (fart.isFriendsOnly) stringResource(Res.string.user_friends_description) else null,
        fart.description,
        meta,
        reactions,
    ).joinToString(separator = ". ") // strings-ok: screen-reader sentence break, not visible text
}

/** Someone else's row: the flavor, and "Friends" on a followers-only fart (a word, not color alone). */
@Composable
private fun TheirRowTags(fart: MapFart) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        FlavorBadge(step = fart.flavorLevel)
        if (fart.isFriendsOnly) Tag(text = stringResource(Res.string.user_friends_tag), color = FartMap.semantic.info)
    }
}

/** Flavor, visibility, and the HIDDEN / POSTING… badges (never color alone: each is a word). */
@Composable
private fun RowTags(fart: MapFart) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        FlavorBadge(step = fart.flavorLevel)
        Tag(text = stringResource(visibilityLabel(fart.visibility)), color = colors.onSurfaceVariant)
        if (fart.isHidden) Tag(text = stringResource(Res.string.profile_history_hidden), color = colors.error)
        if (fart.isPending) Tag(text = stringResource(Res.string.profile_history_posting), color = colors.secondary)
    }
}

@Composable
private fun Tag(text: String, color: Color) {
    Text(
        text = text.displayCaps(),
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = NumericFamily, fontWeight = FontWeight.Bold),
        color = color,
        modifier = Modifier
            .border(1.dp, color.copy(alpha = HIDDEN_TINT_ALPHA), MaterialTheme.shapes.extraSmall)
            .padding(horizontal = Spacing.xs, vertical = Spacing.xxs),
    )
}

/** No farts yet: the joke and "Log your first" (decision 9). */
@Composable
internal fun HistoryEmpty(onLogFirst: () -> Unit, modifier: Modifier = Modifier) {
    EmptyState(
        title = stringResource(Res.string.profile_history_empty_title),
        body = stringResource(Res.string.profile_history_empty_body),
        modifier = modifier.fillMaxWidth().padding(vertical = Spacing.xl),
        action = {
            FartButton(
                text = stringResource(Res.string.profile_history_empty_action),
                onClick = onLogFirst,
                leading = LOG_GLYPH,
            )
        },
    )
}

/** A line with Retry: the first page or a later page failed (decision 11). Rows already loaded stay. */
@Composable
internal fun HistoryRetry(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
            .padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        FartButton(
            text = stringResource(Res.string.state_retry),
            onClick = onRetry,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
        )
    }
}

private const val LOG_GLYPH = "💨"

@Suppress("MagicNumber") // preview sample data
private val previewFarts = listOf(
    MapFart(
        id = "f1", authorUid = "u1", lat = 0.0, lng = 0.0, flavorLevel = 3, timestampEpochMs = 0,
        visibility = VisibilityMode.PUBLIC, description = "Elevator, floor 9. I regret nothing.", intensity = 0.72,
        reactionCount = 12, avatarId = "avatar_free_bean",
    ),
    MapFart(
        id = "f2", authorUid = "u1", lat = 0.0, lng = 0.0, flavorLevel = 5, timestampEpochMs = 0,
        visibility = VisibilityMode.PUBLIC, description = "The library will never be the same", intensity = 1.0,
        isHidden = true,
    ),
    MapFart(
        id = "f3", authorUid = "u1", lat = 0.0, lng = 0.0, flavorLevel = 1, timestampEpochMs = 0,
        visibility = VisibilityMode.PRIVATE, intensity = 0.2, isPending = true,
    ),
)

@Preview
@Composable
@Suppress("MagicNumber") // preview sample data
private fun HistoryRowsPreview() = FartMapTheme {
    Column { previewFarts.forEach { HistoryRow(it, nowEpochMs = 7_200_000, onClick = {}) } }
}

@Preview
@Composable
private fun HistoryEmptyPreview() = FartMapTheme { HistoryEmpty(onLogFirst = {}) }

@Preview
@Composable
private fun HistoryRetryPreview() = FartMapTheme { Box { HistoryRetry("The older stuff didn't load.", onRetry = {}) } }
