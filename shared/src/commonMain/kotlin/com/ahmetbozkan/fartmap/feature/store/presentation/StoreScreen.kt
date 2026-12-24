package com.ahmetbozkan.fartmap.feature.store.presentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.SectionHeader
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.paywall.AllAccessPaywall
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfPack
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.store_offline
import com.ahmetbozkan.fartmap.resources.store_section_avatars
import com.ahmetbozkan.fartmap.resources.store_section_packs
import com.ahmetbozkan.fartmap.resources.store_section_sounds
import com.ahmetbozkan.fartmap.resources.store_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Store tab (`20-store/screens/store.md`). Hosts the sheet of the tapped item; the open target is plain `remember`
 * state (a rotation closes the sheet, one tap reopens it). [openItemId] is an item to land on, handed over once.
 */
@Composable
fun StoreHost(
    onLogWith: (CosmeticPick) -> Unit,
    openItemId: String?,
    onOpenItemConsume: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: StoreViewModel = koinViewModel(),
    soundPlayer: SoundPlayer = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playing by soundPlayer.playing.collectAsStateWithLifecycle()
    val currentOnOpenItemConsume by rememberUpdatedState(onOpenItemConsume)
    val listState = rememberLazyListState()
    var sheetTarget by remember { mutableStateOf<UnlockTarget?>(null) }
    var isPaywallOpen by remember { mutableStateOf(false) }
    DisposableEffect(viewModel) {
        viewModel.onAction(StoreAction.Opened)
        onDispose { viewModel.onAction(StoreAction.Closed) }
    }
    LifecycleStartEffect(viewModel) {
        viewModel.onAction(StoreAction.Shown)
        onStopOrDispose { viewModel.onAction(StoreAction.Hidden) }
    }
    LaunchedEffect(viewModel, openItemId) {
        if (openItemId == null) return@LaunchedEffect
        viewModel.onAction(StoreAction.OpenAt(openItemId))
        currentOnOpenItemConsume()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is StoreEvent.OpenSheet -> {
                    sheetTarget = event.target
                    val row = viewModel.state.value.rows().indexOfItem(event.target.id)
                    // Launched: it waits for the list's first layout, which must not hold back other events.
                    if (event.scrollTo && row != null) launch { listState.scrollToItem(row) }
                }
                is StoreEvent.PlaySound -> soundPlayer.play(event.soundId)
            }
        }
    }
    StoreScreen(
        state = state,
        onAction = viewModel::onAction,
        onOpenAllAccess = { isPaywallOpen = true },
        modifier = modifier,
        playingSoundId = playing,
        listState = listState,
    )
    if (isPaywallOpen) StorePaywall(onClose = { isPaywallOpen = false })
    sheetTarget?.let { target ->
        CosmeticUnlockSheet(
            target = target,
            host = UnlockHost.STORE,
            onDismiss = { sheetTarget = null },
            // The label follows the owned set by itself; the sheet just closes.
            onUnlock = { sheetTarget = null },
            onLogWith = {
                sheetTarget = null
                onLogWith(it)
            },
        )
    }
}

@Composable
private fun StorePaywall(onClose: () -> Unit) =
    AllAccessPaywall(AnalyticsEvent.PaywallSource.STORE, returnTo = UnlockHost.STORE, onClose = onClose)

/** The page, stateless. */
@Composable
fun StoreScreen(
    state: StoreState,
    onAction: (StoreAction) -> Unit,
    onOpenAllAccess: () -> Unit,
    modifier: Modifier = Modifier,
    playingSoundId: String? = null,
    listState: LazyListState = rememberLazyListState(),
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = Spacing.topBarHeight)
                    .padding(horizontal = Spacing.screenEdge),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    text = stringResource(Res.string.store_title).displayCaps(),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
            }
            if (state.isLoading) {
                LoadingShelf()
            } else {
                Shelf(state, onAction, playingSoundId, listState, onOpenAllAccess)
            }
        }
    }
}

@Composable
private fun Shelf(
    state: StoreState,
    onAction: (StoreAction) -> Unit,
    playingSoundId: String?,
    listState: LazyListState,
    onOpenAllAccess: () -> Unit,
) {
    val onTap: (UnlockTarget) -> Unit = { onAction(StoreAction.Tapped(it)) }
    val edge = Modifier.padding(horizontal = Spacing.screenEdge)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = Spacing.xxl),
    ) {
        items(state.rows(), key = { it.key }) { row ->
            when (row) {
                StoreRow.Offline ->
                    OfflineBanner(edge.padding(bottom = Spacing.md), stringResource(Res.string.store_offline))
                is StoreRow.AllAccess -> AllAccessCard(row.isOn, onOpenAllAccess, edge)
                is StoreRow.Header -> SectionHeader(
                    title = stringResource(row.section.title()),
                    modifier = edge.padding(top = Spacing.xl, bottom = Spacing.sm),
                )
                is StoreRow.Packs -> PackRow(row.packs) { pack ->
                    PackCard(pack, state, { onTap(UnlockTarget.Pack(pack.pack.id)) }, PackCardSize)
                }
                is StoreRow.Avatars -> AvatarRow(edge.padding(bottom = Spacing.lg)) { column ->
                    row.items.getOrNull(column)?.let { shelfItem ->
                        AvatarCell(
                            shelfItem = shelfItem,
                            tag = state.priceTag(shelfItem.item.id),
                            onTap = { onTap(UnlockTarget.Item(shelfItem.item.id)) },
                        )
                    }
                }
                is StoreRow.Sound -> SoundRow(
                    shelfItem = row.item,
                    tag = state.priceTag(row.item.item.id),
                    isPlaying = row.item.item.id == playingSoundId,
                    onHear = { onAction(StoreAction.Hear(row.item.item.id)) },
                    onTap = { onTap(UnlockTarget.Item(row.item.item.id)) },
                    modifier = edge,
                )
            }
        }
    }
}

private val PackWidth = 268.dp
private val PackSkeletonHeight = 150.dp
private val PackCardSize = Modifier.width(PackWidth).fillMaxHeight()

private fun StoreSection.title() = when (this) {
    StoreSection.PACKS -> Res.string.store_section_packs
    StoreSection.AVATARS -> Res.string.store_section_avatars
    StoreSection.SOUNDS -> Res.string.store_section_sounds
}

/** Sideways, the next pack peeking in (decision 7). A handful, so a plain row keeps the cards equally high. */
@Composable
private fun PackRow(packs: List<ShelfPack>?, card: @Composable (ShelfPack) -> Unit) = Row(
    modifier = Modifier
        .horizontalScroll(rememberScrollState())
        .height(IntrinsicSize.Max)
        .padding(horizontal = Spacing.screenEdge),
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    packs?.forEach { card(it) } ?: repeat(2) { Skeleton(Modifier.width(PackWidth).height(PackSkeletonHeight)) }
}

@Composable
private fun AvatarRow(modifier: Modifier = Modifier, cell: @Composable (column: Int) -> Unit) = Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    repeat(AVATARS_PER_ROW) { column -> Box(Modifier.weight(1f)) { cell(column) } }
}

/** Skeletons in the page's shape. */
@Composable
private fun LoadingShelf() {
    val loading = stringResource(Res.string.state_loading)
    Column(
        modifier = Modifier.fillMaxSize().semantics(mergeDescendants = true) { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.xl),
    ) {
        PackRow(packs = null) {}
        repeat(2) {
            AvatarRow(Modifier.padding(horizontal = Spacing.screenEdge)) {
                Skeleton(Modifier.fillMaxWidth().height(AvatarSkeletonHeight))
            }
        }
        repeat(2) {
            Skeleton(
                Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge).height(Spacing.minTouchTarget),
            )
        }
    }
}

private val AvatarSkeletonHeight = 112.dp
