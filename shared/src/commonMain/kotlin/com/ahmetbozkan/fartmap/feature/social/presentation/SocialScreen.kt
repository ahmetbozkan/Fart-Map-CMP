package com.ahmetbozkan.fartmap.feature.social.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.AvatarSize
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.fart.DeleteFartDialog
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyAction
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyState
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSheetHost
import com.ahmetbozkan.fartmap.core.presentation.fart.OwnFartDeleter
import com.ahmetbozkan.fartmap.core.presentation.fart.toDetailContent
import com.ahmetbozkan.fartmap.core.presentation.fart.whenText
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_detail_area
import com.ahmetbozkan.fartmap.resources.map_detail_no_words
import com.ahmetbozkan.fartmap.resources.social_card_flavor_intensity
import com.ahmetbozkan.fartmap.resources.social_card_reactions
import com.ahmetbozkan.fartmap.resources.social_card_someone
import com.ahmetbozkan.fartmap.resources.social_card_you
import com.ahmetbozkan.fartmap.resources.social_empty_body
import com.ahmetbozkan.fartmap.resources.social_empty_cta
import com.ahmetbozkan.fartmap.resources.social_empty_title
import com.ahmetbozkan.fartmap.resources.social_end
import com.ahmetbozkan.fartmap.resources.social_error_title
import com.ahmetbozkan.fartmap.resources.social_load_more
import com.ahmetbozkan.fartmap.resources.social_offline
import com.ahmetbozkan.fartmap.resources.social_title
import com.ahmetbozkan.fartmap.resources.social_view_on_map
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.state_retry
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Social tab (SOCIAL-01). [onViewOnMap] switches to the Map tab centered on a fart and [onOpenLogFart] opens Log
 * Fart over the Map tab; the shell does both, so this feature imports no other.
 */
@Composable
fun SocialRoute(
    onViewOnMap: (MapCamera) -> Unit,
    onOpenLogFart: (MapCamera) -> Unit,
    modifier: Modifier = Modifier,
    onOpenStore: () -> Unit = {},
    viewModel: SocialViewModel = koinViewModel(),
    deleter: OwnFartDeleter = koinInject(),
    safetyViewModel: FartSafetyViewModel = koinViewModel(),
    soundPlayer: SoundPlayer = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val safety by safetyViewModel.state.collectAsStateWithLifecycle()
    val currentOnViewOnMap by rememberUpdatedState(onViewOnMap)
    val currentOnOpenLogFart by rememberUpdatedState(onOpenLogFart)
    val currentDeleter by rememberUpdatedState(deleter)
    val currentSoundPlayer by rememberUpdatedState(soundPlayer)
    // The only consumer of the VM's events; the exhaustive `when` makes a new event a compile error here.
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SocialEvent.OpenOnMap -> currentOnViewOnMap(event.camera)
                is SocialEvent.OpenLogFart -> currentOnOpenLogFart(event.camera)
                // Never awaited; a rejection arrives through the shell's snackbar (OwnFartDeleter).
                is SocialEvent.DeleteFart -> currentDeleter.delete(event.fartId)
                is SocialEvent.PlaySound -> currentSoundPlayer.play(event.soundId)
            }
        }
    }
    // A sheet closed or switched any other way takes the report/block flow with it.
    val openFartId = state.selectedFart?.id
    LaunchedEffect(openFartId, safety.fartId) {
        if (safety.fartId != null && safety.fartId != openFartId) safetyViewModel.onAction(FartSafetyAction.Dismiss)
    }
    SocialScreen(
        state = state,
        onAction = viewModel::onAction,
        modifier = modifier,
        safety = safety,
        onSafetyAction = safetyViewModel::onAction,
        onOpenStore = onOpenStore,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    state: SocialState,
    onAction: (SocialAction) -> Unit,
    modifier: Modifier = Modifier,
    safety: FartSafetyState = FartSafetyState(),
    onSafetyAction: (FartSafetyAction) -> Unit = {},
    onOpenStore: () -> Unit = {},
) {
    // The open fart's sheet; at half height the list above it stays scrollable and tappable.
    FartSheetHost(
        fart = state.selectedFart,
        uid = state.uid,
        nowEpochMs = state.nowEpochMs,
        safety = safety,
        onSafetyAction = onSafetyAction,
        onRequestDelete = { onAction(SocialAction.RequestDeleteFromDetail) },
        onDismiss = { onAction(SocialAction.DetailDismissed) },
        onPlaySound = { onAction(SocialAction.PlaySoundTapped) },
        modifier = modifier,
        onOpenStore = onOpenStore,
        onExpand = { onAction(SocialAction.SheetExpanded) },
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = { TopAppBar(title = { Text(stringResource(Res.string.social_title)) }) },
        ) { padding ->
            Box(modifier = Modifier.padding(padding).fillMaxSize()) {
                when (state.phase) {
                    SocialPhase.LOADING -> LoadingCards()
                    SocialPhase.ERROR -> ErrorBody(onRetry = { onAction(SocialAction.Retry) })
                    SocialPhase.EMPTY -> PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = { onAction(SocialAction.Refresh) },
                    ) {
                        EmptyBody(state.isFromCache, onLog = { onAction(SocialAction.LogFartTapped) })
                    }
                    SocialPhase.CONTENT -> PullToRefreshBox(
                        isRefreshing = state.isRefreshing,
                        onRefresh = { onAction(SocialAction.Refresh) },
                    ) {
                        FartList(state, onAction)
                    }
                }
            }
        }
    }
    if (state.pendingDeleteId != null) {
        DeleteFartDialog(
            onConfirm = { onAction(SocialAction.ConfirmDelete) },
            onDismiss = { onAction(SocialAction.DismissDelete) },
        )
    }
}

@Composable
private fun FartList(state: SocialState, onAction: (SocialAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
    ) {
        if (state.isFromCache) item(key = "offline") { OfflineNote() }
        items(state.farts, key = { it.id }) { fart ->
            FartCard(
                fart = fart,
                uid = state.uid,
                nowEpochMs = state.nowEpochMs,
                onTap = { onAction(SocialAction.CardTapped(fart.id)) },
                onViewOnMap = { onAction(SocialAction.ViewOnMap(fart.id)) },
            )
        }
        item(key = "footer") { Footer(state, onLoadMore = { onAction(SocialAction.LoadMore) }) }
    }
}

@Composable
private fun Footer(state: SocialState, onLoadMore: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        when {
            state.isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(Spacing.xxxl))
            state.hasMore -> TextButton(
                onClick = onLoadMore,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(Res.string.social_load_more))
            }
            else -> Text(
                text = stringResource(Res.string.social_end),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = Spacing.md),
            )
        }
    }
}

@Composable
private fun OfflineNote() {
    Text(
        text = stringResource(Res.string.social_offline),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A nearby fart. No author name: "You" or a neutral line (STATE pending decision), and no coordinates. */
@Composable
private fun FartCard(fart: MapFart, uid: String?, nowEpochMs: Long, onTap: () -> Unit, onViewOnMap: () -> Unit) {
    val content = fart.toDetailContent(uid, nowEpochMs)
    Card(onClick = onTap, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(AvatarSize.card)
                        .background(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
                        .clearAndSetSemantics {},
                )
                Column {
                    Text(
                        text = stringResource(
                            if (content.isOwn) Res.string.social_card_you else Res.string.social_card_someone,
                        ),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = whenText(content),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                text = stringResource(
                    Res.string.social_card_flavor_intensity,
                    content.flavorLevel,
                    content.intensityPercent,
                ),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = content.description ?: stringResource(Res.string.map_detail_no_words),
                style = MaterialTheme.typography.bodyLarge,
            )
            Text(
                text = pluralStringResource(Res.plurals.social_card_reactions, fart.reactionCount, fart.reactionCount),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(Res.string.map_detail_area),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(onClick = onViewOnMap, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                Text(stringResource(Res.string.social_view_on_map))
            }
        }
    }
}

@Composable
private fun LoadingCards() {
    val loading = stringResource(Res.string.state_loading)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.screenEdge)
            .clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
    ) {
        repeat(SKELETON_CARDS) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(Spacing.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    SkeletonBar(widthFraction = SKELETON_TITLE)
                    SkeletonBar(widthFraction = 1f)
                    SkeletonBar(widthFraction = SKELETON_SHORT)
                }
            }
        }
    }
}

@Composable
private fun SkeletonBar(widthFraction: Float) {
    Box(
        modifier = Modifier
            .fillMaxWidth(widthFraction)
            .heightIn(min = Spacing.lg)
            .background(MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small),
    )
}

@Composable
private fun ErrorBody(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(Res.string.social_error_title),
            style = MaterialTheme.typography.titleMedium,
        )
        Button(
            onClick = onRetry,
            shape = PillShape,
            modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
        ) {
            Text(stringResource(Res.string.state_retry))
        }
    }
}

@Composable
private fun EmptyBody(isFromCache: Boolean, onLog: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        if (isFromCache) OfflineNote()
        EmptyState(
            title = stringResource(Res.string.social_empty_title),
            body = stringResource(Res.string.social_empty_body),
        )
        Button(onClick = onLog, shape = PillShape, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
            Text(stringResource(Res.string.social_empty_cta))
        }
    }
}

private const val SKELETON_CARDS = 3
private const val SKELETON_TITLE = 0.4f
private const val SKELETON_SHORT = 0.6f
private const val PREVIEW_NOW = 1_764_000_000_000L
private const val PREVIEW_HOUR = 3_600_000L

private fun previewFart(id: String, author: String, words: String?) = MapFart(
    id = id,
    authorUid = author,
    lat = 41.01,
    lng = 28.98,
    flavorLevel = 3,
    timestampEpochMs = PREVIEW_NOW - 2 * PREVIEW_HOUR,
    visibility = VisibilityMode.PUBLIC,
    description = words,
    intensity = 0.7,
    reactionCount = 3,
)

private val previewFarts = listOf(previewFart("a", "me", "Bean soup, again."), previewFart("b", "other", null))
private val previewContent = SocialState(
    phase = SocialPhase.CONTENT,
    farts = previewFarts,
    hasMore = true,
    uid = "me",
    nowEpochMs = PREVIEW_NOW,
)

@Preview
@Composable
private fun SocialLoadingPreview() = FartMapTheme { SocialScreen(SocialState(), {}) }

@Preview
@Composable
private fun SocialContentPreview() = FartMapTheme { SocialScreen(previewContent, {}) }

@Preview
@Composable
private fun SocialContentOfflinePreview() = FartMapTheme {
    SocialScreen(previewContent.copy(isFromCache = true, hasMore = false), {})
}

@Preview
@Composable
private fun SocialEmptyPreview() = FartMapTheme {
    SocialScreen(SocialState(phase = SocialPhase.EMPTY), {})
}

@Preview
@Composable
private fun SocialErrorPreview() = FartMapTheme {
    SocialScreen(SocialState(phase = SocialPhase.ERROR, error = AppError.NetworkUnavailable), {})
}
