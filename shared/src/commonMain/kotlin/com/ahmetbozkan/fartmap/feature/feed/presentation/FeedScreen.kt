package com.ahmetbozkan.fartmap.feature.feed.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.design.components.FlavorBadge
import com.ahmetbozkan.fartmap.core.design.components.IntensityMeter
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.SegmentedControl
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.navigation.FartLink
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.fart.AuthorName
import com.ahmetbozkan.fartmap.core.presentation.fart.DeleteFartDialog
import com.ahmetbozkan.fartmap.core.presentation.fart.DistanceBucket
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyAction
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyState
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyViewModel
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSheetHost
import com.ahmetbozkan.fartmap.core.presentation.fart.OwnFartDeleter
import com.ahmetbozkan.fartmap.core.presentation.fart.emoji
import com.ahmetbozkan.fartmap.core.presentation.fart.toDetailContent
import com.ahmetbozkan.fartmap.core.presentation.fart.whenText
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.feed_author_open
import com.ahmetbozkan.fartmap.resources.feed_distance_km
import com.ahmetbozkan.fartmap.resources.feed_distance_under_km
import com.ahmetbozkan.fartmap.resources.feed_error_body
import com.ahmetbozkan.fartmap.resources.feed_error_title
import com.ahmetbozkan.fartmap.resources.feed_first_reaction
import com.ahmetbozkan.fartmap.resources.feed_following_none_body
import com.ahmetbozkan.fartmap.resources.feed_following_none_cta
import com.ahmetbozkan.fartmap.resources.feed_following_none_title
import com.ahmetbozkan.fartmap.resources.feed_following_quiet_body
import com.ahmetbozkan.fartmap.resources.feed_following_quiet_cta
import com.ahmetbozkan.fartmap.resources.feed_following_quiet_title
import com.ahmetbozkan.fartmap.resources.feed_nearby_empty_body
import com.ahmetbozkan.fartmap.resources.feed_nearby_empty_log
import com.ahmetbozkan.fartmap.resources.feed_nearby_empty_title
import com.ahmetbozkan.fartmap.resources.feed_offline
import com.ahmetbozkan.fartmap.resources.feed_open_map
import com.ahmetbozkan.fartmap.resources.feed_page_error
import com.ahmetbozkan.fartmap.resources.feed_reach_camera
import com.ahmetbozkan.fartmap.resources.feed_reach_km
import com.ahmetbozkan.fartmap.resources.feed_reach_widened
import com.ahmetbozkan.fartmap.resources.feed_reactions
import com.ahmetbozkan.fartmap.resources.feed_segment_following
import com.ahmetbozkan.fartmap.resources.feed_segment_nearby
import com.ahmetbozkan.fartmap.resources.feed_someone
import com.ahmetbozkan.fartmap.resources.feed_title
import com.ahmetbozkan.fartmap.resources.feed_use_location
import com.ahmetbozkan.fartmap.resources.feed_view_on_map
import com.ahmetbozkan.fartmap.resources.feed_you
import com.ahmetbozkan.fartmap.resources.map_detail_no_words
import com.ahmetbozkan.fartmap.resources.map_official_title
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.state_retry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Feed tab (`15-feed/screens/feed.md`). The shell owns every way out, so this feature imports no other:
 * [onOpenOnMap] (Map tab with the fart's sheet, Back returns here), [onOpenUser] (a profile, source Feed), [onOpenLog],
 * [onOpenMap], [onFindPeople] (Map tab on Everyone). [scrollToTopSignal] changes when the Feed tab is tapped again.
 */
@Suppress("LongParameterList") // every exit the shell owns
@Composable
fun FeedRoute(
    onOpenOnMap: (FartLink) -> Unit,
    onOpenUser: (String) -> Unit,
    onOpenLog: () -> Unit,
    onOpenMap: () -> Unit,
    onFindPeople: () -> Unit,
    modifier: Modifier = Modifier,
    scrollToTopSignal: Int = 0,
    onOpenStore: (String) -> Unit = {},
    viewModel: FeedViewModel = koinViewModel(),
    deleter: OwnFartDeleter = koinInject(),
    safetyViewModel: FartSafetyViewModel = koinViewModel(),
    soundPlayer: SoundPlayer = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val safety by safetyViewModel.state.collectAsStateWithLifecycle()
    val currentOnOpenOnMap by rememberUpdatedState(onOpenOnMap)
    val currentOnOpenUser by rememberUpdatedState(onOpenUser)
    val currentOnOpenLog by rememberUpdatedState(onOpenLog)
    val currentOnOpenMap by rememberUpdatedState(onOpenMap)
    val currentOnFindPeople by rememberUpdatedState(onFindPeople)
    val currentDeleter by rememberUpdatedState(deleter)
    val currentSoundPlayer by rememberUpdatedState(soundPlayer)
    // The only consumer of the VM's events; the exhaustive `when` makes a new event a compile error here.
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FeedEvent.OpenOnMap -> currentOnOpenOnMap(event.link)
                is FeedEvent.OpenUser -> currentOnOpenUser(event.uid)
                FeedEvent.OpenLog -> currentOnOpenLog()
                FeedEvent.OpenMap -> currentOnOpenMap()
                FeedEvent.FindPeople -> currentOnFindPeople()
                // Never awaited; a rejection arrives through the shell's snackbar (OwnFartDeleter).
                is FeedEvent.DeleteFart -> currentDeleter.delete(event.fartId)
                is FeedEvent.PlaySound -> currentSoundPlayer.play(event.soundId)
            }
        }
    }
    // The tab came into view (it is composed only while selected): a stale list refreshes.
    LaunchedEffect(viewModel) { viewModel.onAction(FeedAction.Shown) }
    // A sheet closed or switched any other way takes the report/block flow with it.
    val openFartId = state.selectedFart?.id
    LaunchedEffect(openFartId, safety.fartId) {
        if (safety.fartId != null && safety.fartId != openFartId) safetyViewModel.onAction(FartSafetyAction.Dismiss)
    }
    FeedScreen(
        state = state,
        onAction = viewModel::onAction,
        modifier = modifier,
        safety = safety,
        onSafetyAction = safetyViewModel::onAction,
        onOpenStore = onOpenStore,
        scrollToTopSignal = scrollToTopSignal,
    )
}

@Suppress("LongParameterList") // the screen's state, its actions and the sheet's
@Composable
fun FeedScreen(
    state: FeedState,
    onAction: (FeedAction) -> Unit,
    modifier: Modifier = Modifier,
    safety: FartSafetyState = FartSafetyState(),
    onSafetyAction: (FartSafetyAction) -> Unit = {},
    onOpenStore: (String) -> Unit = {},
    scrollToTopSignal: Int = 0,
) {
    // The open fart's sheet; at half height the list above it stays scrollable and tappable.
    FartSheetHost(
        fart = state.selectedFart,
        uid = state.uid,
        nowEpochMs = state.nowEpochMs,
        safety = safety,
        onSafetyAction = onSafetyAction,
        onRequestDelete = { onAction(FeedAction.RequestDeleteFromDetail) },
        onDismiss = { onAction(FeedAction.DetailDismissed) },
        onPlaySound = { onAction(FeedAction.PlaySoundTapped) },
        modifier = modifier,
        onOpenStore = onOpenStore,
        onExpand = { onAction(FeedAction.SheetExpanded) },
        onOpenAuthor = { onAction(FeedAction.AuthorTapped(it)) },
    ) {
        FeedBody(state, onAction, scrollToTopSignal)
    }
    if (state.pendingDeleteId != null) {
        DeleteFartDialog(
            onConfirm = { onAction(FeedAction.ConfirmDelete) },
            onDismiss = { onAction(FeedAction.DismissDelete) },
        )
    }
}

@Composable
private fun FeedBody(state: FeedState, onAction: (FeedAction) -> Unit, scrollToTopSignal: Int) {
    // One scroll position per segment, kept across switches.
    val nearbyList = rememberLazyListState()
    val followingList = rememberLazyListState()
    val segment = state.segment
    val listState = if (segment == FeedSegment.FOLLOWING) followingList else nearbyList
    // Only a new reselect scrolls: coming back to the tab recomposes with an old signal and keeps the position.
    var seenSignal by rememberSaveable { mutableIntStateOf(scrollToTopSignal) }
    LaunchedEffect(scrollToTopSignal) {
        if (scrollToTopSignal != seenSignal) {
            seenSignal = scrollToTopSignal
            listState.animateScrollToItem(0)
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(Res.string.feed_title),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier
                .padding(horizontal = Spacing.screenEdge, vertical = Spacing.md)
                .semantics { heading() },
        )
        SegmentedControl(
            options = listOf(
                stringResource(Res.string.feed_segment_nearby),
                stringResource(Res.string.feed_segment_following),
            ),
            selectedIndex = if (segment == FeedSegment.FOLLOWING) 1 else 0,
            onSelect = { onAction(FeedAction.SegmentSelected(FeedSegment.entries[it])) },
            modifier = Modifier.padding(horizontal = Spacing.screenEdge).fillMaxWidth(),
        )
        if (state.isOffline) {
            OfflineBanner(
                text = stringResource(Res.string.feed_offline),
                modifier = Modifier.padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
            )
        }
        if (segment == FeedSegment.NEARBY) NearbyHeader(state, onAction)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (segment == null) {
                Skeletons()
            } else {
                SegmentBody(state, segment, listState, onAction)
            }
        }
    }
}

@Composable
private fun NearbyHeader(state: FeedState, onAction: (FeedAction) -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = if (state.centre == NearbyCentre.DEVICE) {
                    pluralStringResource(Res.plurals.feed_reach_km, state.reachKm, state.reachKm)
                } else {
                    stringResource(Res.string.feed_reach_camera)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (state.centre == NearbyCentre.MAP_CAMERA) {
                AssistChip(
                    onClick = { onAction(FeedAction.UseMyLocation) },
                    label = { Text(stringResource(Res.string.feed_use_location)) },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                )
            }
        }
        if (state.widened && state.nearby.phase == FeedPhase.CONTENT) {
            Text(
                text = stringResource(Res.string.feed_reach_widened),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SegmentBody(
    state: FeedState,
    segment: FeedSegment,
    listState: LazyListState,
    onAction: (FeedAction) -> Unit,
) {
    val list = state.list(segment)
    when (list.phase) {
        FeedPhase.LOADING -> Skeletons()
        FeedPhase.ERROR -> ErrorBody(onRetry = { onAction(FeedAction.Retry) })
        FeedPhase.EMPTY, FeedPhase.CONTENT -> PullToRefreshBox(
            isRefreshing = list.isRefreshing,
            onRefresh = { onAction(FeedAction.Refresh) },
        ) {
            val rows = state.visibleRows(segment)
            if (rows.isEmpty()) {
                EmptyBody(state, segment, onAction)
            } else {
                Rows(state, rows, list, listState, onAction)
            }
        }
    }
}

@Composable
private fun Rows(
    state: FeedState,
    rows: List<FeedRow>,
    list: FeedList,
    listState: LazyListState,
    onAction: (FeedAction) -> Unit,
) {
    val currentOnAction by rememberUpdatedState(onAction)
    // Infinite scroll: near the end asks for the next page; the VM ignores repeats and the end of the list.
    val nearEnd by remember(listState) {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - LOAD_AHEAD
        }
    }
    LaunchedEffect(listState, list.next, list.pageFailed) {
        snapshotFlow { nearEnd }
            .distinctUntilChanged()
            .filter { it && list.next != null && !list.pageFailed }
            .collect { currentOnAction(FeedAction.LoadMore) }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
    ) {
        items(rows, key = { it.fart.id }) { row ->
            FeedRowCard(
                row = row,
                uid = state.uid,
                name = state.names[row.fart.authorUid],
                nowEpochMs = state.nowEpochMs,
                onAction = onAction,
            )
        }
        item(key = "footer") { Footer(list, onRetry = { onAction(FeedAction.LoadMore) }) }
    }
}

@Composable
private fun Footer(list: FeedList, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        when {
            list.isLoadingMore -> CircularProgressIndicator(modifier = Modifier.size(Spacing.xxxl))
            list.pageFailed -> Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(stringResource(Res.string.feed_page_error), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                    Text(stringResource(Res.string.state_retry))
                }
            }
        }
    }
}

/** One fart: author, time, flavor and intensity, words, reactions, distance, View on Map. No coordinates. */
@Composable
private fun FeedRowCard(
    row: FeedRow,
    uid: String?,
    name: AuthorName?,
    nowEpochMs: Long,
    onAction: (FeedAction) -> Unit,
) {
    val fart = row.fart
    val content = fart.toDetailContent(uid, nowEpochMs)
    Card(onClick = { onAction(FeedAction.RowTapped(fart.id)) }, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(Spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            AuthorLine(fart, content.isOwn, name, whenText(content), onAction)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (!fart.isOfficial) FlavorBadge(step = content.flavorLevel)
                IntensityMeter(percent = content.intensityPercent, flavorStep = content.flavorLevel)
            }
            Text(
                text = content.description ?: stringResource(Res.string.map_detail_no_words),
                style = MaterialTheme.typography.bodyLarge,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                    if (row.countsKnown) ReactionLine(fart)
                    row.distance?.let { DistanceLine(it) }
                }
                OutlinedButton(
                    onClick = { onAction(FeedAction.ViewOnMap(fart.id)) },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text(stringResource(Res.string.feed_view_on_map))
                }
            }
        }
    }
}

@Composable
private fun AuthorLine(
    fart: MapFart,
    isOwn: Boolean,
    name: AuthorName?,
    whenLine: String,
    onAction: (FeedAction) -> Unit,
) {
    val label = when {
        isOwn -> stringResource(Res.string.feed_you)
        fart.isOfficial -> stringResource(Res.string.map_official_title)
        name is AuthorName.Known -> name.name
        else -> stringResource(Res.string.feed_someone)
    }
    // Someone else's name opens their profile; "You" and the official landmark open nothing.
    val opensProfile = !isOwn && !fart.isOfficial
    val openLabel = stringResource(Res.string.feed_author_open, label)
    val tap = if (opensProfile) {
        Modifier.clickable(onClickLabel = openLabel) { onAction(FeedAction.AuthorTapped(fart.authorUid)) }
    } else {
        Modifier
    }
    Row(
        modifier = tap.heightIn(min = Spacing.minTouchTarget),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = avatarGlyph(fart.avatarId),
            size = AvatarScale.Small,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Column {
            Text(text = label, style = MaterialTheme.typography.titleMedium)
            Text(
                text = whenLine,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ReactionLine(fart: MapFart) {
    val text = if (fart.reactionCount <= 0) {
        stringResource(Res.string.feed_first_reaction)
    } else {
        val count = pluralStringResource(Res.plurals.feed_reactions, fart.reactionCount, fart.reactionCount)
        // The two most used reactions lead the count, e.g. "💀🤢 12 reactions".
        topEmojis(fart.reactionBreakdown) + count // strings-ok: emoji prefix, no translated text glued
    }
    Text(text = text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun DistanceLine(distance: DistanceBucket) {
    Text(
        text = when (distance) {
            DistanceBucket.UnderOneKm -> stringResource(Res.string.feed_distance_under_km)
            is DistanceBucket.Km -> pluralStringResource(Res.plurals.feed_distance_km, distance.km, distance.km)
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun topEmojis(breakdown: Map<ReactionType, Int>): String {
    val top = breakdown.filterValues { it > 0 }.entries
        .sortedByDescending { it.value }
        .take(TOP_REACTIONS)
        .joinToString(separator = "") { it.key.emoji() }
    return if (top.isEmpty()) "" else "$top "
}

@Composable
private fun EmptyBody(state: FeedState, segment: FeedSegment, onAction: (FeedAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        when {
            segment == FeedSegment.NEARBY -> {
                EmptyState(
                    title = stringResource(Res.string.feed_nearby_empty_title),
                    body = stringResource(Res.string.feed_nearby_empty_body),
                )
                PrimaryAction(Res.string.feed_nearby_empty_log) { onAction(FeedAction.LogFirstTapped) }
                TextButton(
                    onClick = { onAction(FeedAction.OpenMapTapped) },
                    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text(stringResource(Res.string.feed_open_map))
                }
            }
            !state.followsAnyone -> {
                EmptyState(
                    title = stringResource(Res.string.feed_following_none_title),
                    body = stringResource(Res.string.feed_following_none_body),
                )
                PrimaryAction(Res.string.feed_following_none_cta) { onAction(FeedAction.FindPeopleTapped) }
            }
            else -> {
                EmptyState(
                    title = stringResource(Res.string.feed_following_quiet_title),
                    body = stringResource(Res.string.feed_following_quiet_body),
                )
                PrimaryAction(Res.string.feed_following_quiet_cta) {
                    onAction(FeedAction.SegmentSelected(FeedSegment.NEARBY))
                }
            }
        }
    }
}

@Composable
private fun PrimaryAction(label: StringResource, onClick: () -> Unit) {
    Button(onClick = onClick, shape = PillShape, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
        Text(stringResource(label))
    }
}

@Composable
private fun Skeletons() {
    val loading = stringResource(Res.string.state_loading)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Spacing.screenEdge)
            .clearAndSetSemantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
    ) {
        repeat(SKELETON_ROWS) {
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
        EmptyState(
            title = stringResource(Res.string.feed_error_title),
            body = stringResource(Res.string.feed_error_body),
            action = { PrimaryAction(Res.string.state_retry, onRetry) },
        )
    }
}

private const val LOAD_AHEAD = 3
private const val TOP_REACTIONS = 2
private const val SKELETON_ROWS = 4
private const val SKELETON_TITLE = 0.4f
private const val SKELETON_SHORT = 0.6f
private const val PREVIEW_NOW = 1_764_000_000_000L
private const val PREVIEW_HOUR = 3_600_000L

private fun previewFart(id: String, author: String, words: String?, reactions: Int) = MapFart(
    id = id,
    authorUid = author,
    lat = 41.01,
    lng = 28.98,
    flavorLevel = 3,
    timestampEpochMs = PREVIEW_NOW - 2 * PREVIEW_HOUR,
    visibility = VisibilityMode.PUBLIC,
    description = words,
    intensity = 0.7,
    reactionCount = reactions,
    reactionBreakdown = if (reactions > 0) mapOf(ReactionType.DEAD to reactions) else emptyMap(),
)

private val previewRows = listOf(
    FeedRow(previewFart("a", "me", "Bean soup, again.", 0)),
    FeedRow(previewFart("b", "gary", null, 12), distance = DistanceBucket.Km(3)),
    FeedRow(previewFart("c", "toot", "Elevator. Sorry.", 4), countsKnown = false),
)
private val previewContent = FeedState(
    segment = FeedSegment.NEARBY,
    nearby = FeedList(phase = FeedPhase.CONTENT, rows = previewRows),
    reachKm = 2,
    uid = "me",
    names = mapOf("gary" to AuthorName.Known("Gassy Gary")),
    nowEpochMs = PREVIEW_NOW,
)

@Preview
@Composable
private fun FeedLoadingPreview() = FartMapTheme { FeedScreen(FeedState(segment = FeedSegment.NEARBY), {}) }

@Preview
@Composable
private fun FeedContentPreview() = FartMapTheme { FeedScreen(previewContent, {}) }

@Preview
@Composable
private fun FeedCameraWidenedPreview() = FartMapTheme {
    FeedScreen(previewContent.copy(centre = NearbyCentre.MAP_CAMERA, widened = true), {})
}

@Preview
@Composable
private fun FeedPageErrorOfflinePreview() = FartMapTheme {
    FeedScreen(previewContent.copy(isOffline = true, nearby = previewContent.nearby.copy(pageFailed = true)), {})
}

@Preview
@Composable
private fun FeedNearbyEmptyPreview() = FartMapTheme {
    FeedScreen(FeedState(segment = FeedSegment.NEARBY, nearby = FeedList(phase = FeedPhase.EMPTY)), {})
}

@Preview
@Composable
private fun FeedFollowingNonePreview() = FartMapTheme {
    FeedScreen(FeedState(segment = FeedSegment.FOLLOWING, following = FeedList(phase = FeedPhase.EMPTY)), {})
}

@Preview
@Composable
private fun FeedFollowingQuietPreview() = FartMapTheme {
    FeedScreen(
        FeedState(
            segment = FeedSegment.FOLLOWING,
            following = FeedList(phase = FeedPhase.EMPTY),
            followsAnyone = true,
        ),
        {},
    )
}

@Preview
@Composable
private fun FeedErrorPreview() = FartMapTheme {
    FeedScreen(
        FeedState(
            segment = FeedSegment.NEARBY,
            nearby = FeedList(phase = FeedPhase.ERROR, error = AppError.NetworkUnavailable),
        ),
        {},
    )
}
