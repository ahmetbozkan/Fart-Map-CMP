package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.StatCard
import com.ahmetbozkan.fartmap.core.domain.profile.flagEmoji
import com.ahmetbozkan.fartmap.core.platform.countryDisplayName
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.profile_countries_body
import com.ahmetbozkan.fartmap.resources.profile_countries_title
import com.ahmetbozkan.fartmap.resources.profile_stat_countries
import com.ahmetbozkan.fartmap.resources.profile_stat_countries_action
import com.ahmetbozkan.fartmap.resources.profile_stat_farts
import com.ahmetbozkan.fartmap.resources.profile_stat_reactions
import com.ahmetbozkan.fartmap.resources.profile_stats_failed_body
import com.ahmetbozkan.fartmap.resources.profile_stats_failed_title
import com.ahmetbozkan.fartmap.resources.profile_streak_best
import com.ahmetbozkan.fartmap.resources.profile_streak_description
import com.ahmetbozkan.fartmap.resources.profile_streak_label
import com.ahmetbozkan.fartmap.resources.profile_streak_lapsed_1
import com.ahmetbozkan.fartmap.resources.profile_streak_lapsed_2
import com.ahmetbozkan.fartmap.resources.profile_streak_lapsed_3
import com.ahmetbozkan.fartmap.resources.profile_streak_new
import com.ahmetbozkan.fartmap.resources.profile_streak_no_best
import com.ahmetbozkan.fartmap.resources.profile_streak_open_1
import com.ahmetbozkan.fartmap.resources.profile_streak_open_2
import com.ahmetbozkan.fartmap.resources.profile_streak_open_3
import com.ahmetbozkan.fartmap.resources.profile_streak_value
import com.ahmetbozkan.fartmap.resources.state_retry
import com.ahmetbozkan.fartmap.resources.user_streak_lapsed_1
import com.ahmetbozkan.fartmap.resources.user_streak_lapsed_2
import com.ahmetbozkan.fartmap.resources.user_streak_lapsed_3
import com.ahmetbozkan.fartmap.resources.user_streak_new_1
import com.ahmetbozkan.fartmap.resources.user_streak_new_2
import com.ahmetbozkan.fartmap.resources.user_streak_new_3
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val openLines = listOf(
    Res.string.profile_streak_open_1,
    Res.string.profile_streak_open_2,
    Res.string.profile_streak_open_3
)
private val lapsedLines =
    listOf(Res.string.profile_streak_lapsed_1, Res.string.profile_streak_lapsed_2, Res.string.profile_streak_lapsed_3)

/** Someone else's calm lines (other-profiles screen decision 6). */
private val otherLines = mapOf(
    StreakHint.OTHER_NEW to listOf(Res.string.user_streak_new_1, Res.string.user_streak_new_2, Res.string.user_streak_new_3),
    StreakHint.OTHER_LAPSED to
        listOf(Res.string.user_streak_lapsed_1, Res.string.user_streak_lapsed_2, Res.string.user_streak_lapsed_3),
)

/** One line of the pool, stable for a given streak/best so it doesn't change on every recomposition. */
private fun pick(
    pool: List<StringResource>,
    seed: Int
): StringResource = pool[((seed % pool.size) + pool.size) % pool.size]

/** The streak: a big "🔥 N" with "day streak" and "best M" stacked beside it, then the calm hint (decision 4). */
@Composable
internal fun StreakBlock(stats: ProfileStats, modifier: Modifier = Modifier, seed: Int = stats.best) {
    val colors = MaterialTheme.colorScheme
    val warm = FartMap.semantic.warning
    val description =
        pluralStringResource(Res.plurals.profile_streak_description, stats.streak, stats.streak, stats.best)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, MaterialTheme.shapes.large)
            .padding(Spacing.lg)
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Text(
                text = stringResource(Res.string.profile_streak_value, stats.streak),
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = NumericFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = if (stats.streak > 0) warm else colors.onSurfaceVariant,
                modifier = Modifier.clearAndSetSemantics {},
            )
            Column(modifier = Modifier.clearAndSetSemantics {}) {
                Text(
                    text = pluralStringResource(Res.plurals.profile_streak_label, stats.streak),
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                )
                Text(
                    text = if (stats.best > 0) {
                        stringResource(Res.string.profile_streak_best, stats.best)
                    } else {
                        stringResource(Res.string.profile_streak_no_best)
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = warm,
                )
            }
        }
        val hint = when (stats.hint) {
            StreakHint.NEW -> Res.string.profile_streak_new
            StreakHint.TODAY_OPEN -> pick(openLines, stats.streak)
            StreakHint.LAPSED -> pick(lapsedLines, stats.best)
            StreakHint.OTHER_NEW, StreakHint.OTHER_LAPSED -> pick(otherLines.getValue(stats.hint), seed)
            StreakHint.NONE -> null
        }
        hint?.let {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
    }
}

/** Farts · Reactions · Countries, each with its icon bubble; only Countries is tappable (it opens the list). */
@Composable
internal fun StatCards(stats: ProfileStats, onOpenCountries: () -> Unit, modifier: Modifier = Modifier) {
    val countriesAction = stringResource(Res.string.profile_stat_countries_action)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        StatCard(
            icon = FARTS_ICON,
            label = stringResource(Res.string.profile_stat_farts),
            value = stats.farts.toString(),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            icon = REACTIONS_ICON,
            label = stringResource(Res.string.profile_stat_reactions),
            value = stats.reactions.toString(),
            warm = true,
            modifier = Modifier.weight(1f),
        )
        StatCard(
            icon = COUNTRIES_ICON,
            label = stringResource(Res.string.profile_stat_countries),
            value = stats.countryCount.toString(),
            accent = stats.countryCount > 0,
            modifier = Modifier
                .weight(1f)
                .then(
                    if (stats.countryCount > 0) {
                        Modifier.clickable(
                            role = Role.Button,
                            onClickLabel = countriesAction,
                            onClick = onOpenCountries
                        )
                    } else {
                        Modifier
                    },
                ),
        )
    }
}

/** Someone else's Farts and Countries (other-profiles screen decision 1): numbers only, nothing to open. */
@Composable
internal fun PublicStatCards(stats: ProfileStats, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        StatCard(
            icon = FARTS_ICON,
            label = stringResource(Res.string.profile_stat_farts),
            value = stats.farts.toString(),
            modifier = Modifier.weight(1f),
        )
        StatCard(
            icon = COUNTRIES_ICON,
            label = stringResource(Res.string.profile_stat_countries),
            value = stats.countryCount.toString(),
            accent = stats.countryCount > 0,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Placeholders while the stats arrive (decision 10). */
@Composable
internal fun StatsSkeleton(modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Skeleton(Modifier.fillMaxWidth().heightIn(min = StreakPlaceholder))
        Skeleton(Modifier.fillMaxWidth().heightIn(min = StatsPlaceholder))
    }
}

/** The stats listener failed: a line and Retry; the stat cards are hidden (decision 11). */
@Composable
internal fun StatsFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, MaterialTheme.shapes.large)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(text = stringResource(Res.string.profile_stats_failed_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(Res.string.profile_stats_failed_body),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
        FartButton(
            text = stringResource(Res.string.state_retry),
            onClick = onRetry,
            variant = ButtonVariant.Secondary,
            size = ButtonSize.Small,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

/** Every country marked, in the order marked: flag, name in the device language, code (decision 6). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CountriesSheet(countries: List<String>, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        CountriesContent(countries)
    }
}

/** The sheet body, stateless (also used by the preview, which can't host a modal window). */
@Composable
internal fun CountriesContent(countries: List<String>, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.sheetPadding).padding(bottom = Spacing.xl)) {
        Text(
            text = pluralStringResource(Res.plurals.profile_countries_title, countries.size, countries.size),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.profile_countries_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = Spacing.sm),
        )
        countries.forEach { code ->
            val name = countryDisplayName(code) ?: code
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(
                    min = Spacing.minTouchTarget
                ).semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Text(
                    text = flagEmoji(code).orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.clearAndSetSemantics {},
                )
                Text(text = name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    text = code,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

private const val FARTS_ICON = "💨"
private const val REACTIONS_ICON = "😵"
private const val COUNTRIES_ICON = "🌍"
private val StreakPlaceholder = Spacing.huge + Spacing.xxxl
private val StatsPlaceholder = Spacing.huge + Spacing.lg

private val previewStats = ProfileStats(
    streak = 5,
    best = 9,
    hint = StreakHint.TODAY_OPEN,
    farts = 128,
    reactions = 340,
    countryCount = 4,
    countries = listOf("TR", "FR", "DE", "US"),
)

@Preview
@Composable
private fun StreakBlockPreview() = FartMapTheme { StreakBlock(previewStats) }

@Preview
@Composable
private fun StreakBlockLapsedPreview() = FartMapTheme {
    StreakBlock(previewStats.copy(streak = 0, hint = StreakHint.LAPSED))
}

@Preview
@Composable
private fun StatCardsPreview() = FartMapTheme { StatCards(previewStats, onOpenCountries = {}) }

@Preview
@Composable
private fun CountriesPreview() = FartMapTheme { CountriesContent(previewStats.countries) }
