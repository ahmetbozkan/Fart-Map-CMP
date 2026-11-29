package com.ahmetbozkan.fartmap.feature.rank.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.NumericFontFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.LinkAccountCard
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_conflict
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.rank_empty_body
import com.ahmetbozkan.fartmap.resources.rank_empty_title
import com.ahmetbozkan.fartmap.resources.rank_error
import com.ahmetbozkan.fartmap.resources.rank_stat_days
import com.ahmetbozkan.fartmap.resources.rank_stat_farts
import com.ahmetbozkan.fartmap.resources.rank_stat_loading
import com.ahmetbozkan.fartmap.resources.rank_stat_reactions
import com.ahmetbozkan.fartmap.resources.rank_teaser_body
import com.ahmetbozkan.fartmap.resources.rank_teaser_title
import com.ahmetbozkan.fartmap.resources.rank_title
import com.ahmetbozkan.fartmap.resources.state_retry
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun RankRoute(modifier: Modifier = Modifier, viewModel: RankViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            val message = when (event) {
                RankEvent.Linked -> getString(Res.string.link_card_success)
                RankEvent.LinkConflict -> getString(Res.string.link_card_conflict)
                is RankEvent.ShowMessage -> getString(event.error.messageResource())
            }
            snackbar.showSnackbar(message)
        }
    }
    RankScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
}

/**
 * Rank tab, Phase 1 (`RankTabScreen.md`): own counters, the leaderboard teaser and the guest link card. No purchase
 * prompt and no other users (Monetization.md §6). Loading shows the cards with a placeholder instead of numbers.
 */
@Composable
fun RankScreen(
    state: RankState,
    onAction: (RankAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(Res.string.rank_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.heightIn(min = Spacing.topBarHeight).padding(top = Spacing.sm),
            )
            if (state.canLink) {
                LinkAccountCard(linking = state.linking, onLink = { onAction(RankAction.LinkGoogle) })
            }
            when (state.phase) {
                RankPhase.ERROR -> StatsError(onRetry = { onAction(RankAction.Retry) })
                RankPhase.EMPTY -> {
                    EmptyNote()
                    StatCards(state.stats)
                }
                RankPhase.LOADING, RankPhase.LOADED -> StatCards(state.stats)
            }
            TeaserCard()
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** The three counters; [stats] null means still loading (placeholders, announced as "Counting…"). */
@Composable
private fun StatCards(stats: UserStats?) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        StatCard(Res.string.rank_stat_farts, stats?.fartsLogged)
        StatCard(Res.string.rank_stat_reactions, stats?.reactionsReceived)
        StatCard(Res.string.rank_stat_days, stats?.daysActive)
    }
}

@Composable
private fun StatCard(label: StringResource, value: Int?) {
    val loading = stringResource(Res.string.rank_stat_loading)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(Spacing.cardPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(
                text = value?.toString() ?: PLACEHOLDER,
                style = MaterialTheme.typography.headlineMedium,
                fontFamily = NumericFontFamily,
                modifier = if (value == null) Modifier.semantics { contentDescription = loading } else Modifier,
            )
        }
    }
}

@Composable
private fun EmptyNote() {
    Column {
        Text(text = stringResource(Res.string.rank_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(Res.string.rank_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.xs),
        )
    }
}

@Composable
private fun StatsError(onRetry: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.cardPadding)) {
            Text(text = stringResource(Res.string.rank_error), style = MaterialTheme.typography.bodyLarge)
            Button(
                onClick = onRetry,
                shape = PillShape,
                modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(Res.string.state_retry))
            }
        }
    }
}

@Composable
private fun TeaserCard() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.cardPadding)) {
            Text(text = stringResource(Res.string.rank_teaser_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(Res.string.rank_teaser_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

private const val PLACEHOLDER = "–"

private val previewStats = UserStats(fartsLogged = 42, reactionsReceived = 117, daysActive = 9)

@Preview
@Composable
private fun RankLoadingPreview() = FartMapTheme { RankScreen(RankState(), {}) }

@Preview
@Composable
private fun RankEmptyGuestPreview() = FartMapTheme {
    RankScreen(RankState(phase = RankPhase.EMPTY, stats = UserStats.ZERO, canLink = true), {})
}

@Preview
@Composable
private fun RankLoadedPreview() = FartMapTheme {
    RankScreen(RankState(phase = RankPhase.LOADED, stats = previewStats), {})
}

@Preview
@Composable
private fun RankErrorPreview() = FartMapTheme { RankScreen(RankState(phase = RankPhase.ERROR), {}) }

@Preview
@Composable
private fun RankLoadedDarkPreview() = FartMapTheme(darkTheme = true) {
    RankScreen(RankState(phase = RankPhase.LOADED, stats = previewStats, canLink = true, linking = true), {})
}
