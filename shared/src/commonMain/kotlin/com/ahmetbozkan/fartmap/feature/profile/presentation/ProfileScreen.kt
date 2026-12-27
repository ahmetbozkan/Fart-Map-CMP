package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.LinkAccountCard
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.SectionHeader
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionPreview
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionTileItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.presentation.paywall.AllAccessPaywall
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.edit_profile_saved
import com.ahmetbozkan.fartmap.resources.link_card_conflict
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.profile_history_failed
import com.ahmetbozkan.fartmap.resources.profile_history_page_failed
import com.ahmetbozkan.fartmap.resources.profile_history_title
import com.ahmetbozkan.fartmap.resources.profile_offline
import com.ahmetbozkan.fartmap.resources.profile_settings
import com.ahmetbozkan.fartmap.resources.profile_title
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** How close to the last row (in rows) the next page starts loading. */
private const val LOAD_AHEAD = 4
private const val SETTINGS_GLYPH = "⚙︎"
private const val HISTORY_SKELETON_ROWS = 3

/**
 * Collects the ViewModel, shows its snackbars and hosts the avatar picker, the countries sheet and the unlock sheet.
 * The open unlock target is plain `remember` state (a rotation closes the sheet, one tap reopens it), as in the
 * Store. An unlock is reported by the sheet only from the server mirror, and the avatar is then worn. Each time the
 * tab is shown again the history's older pages reload (decision 8). The edit sheet's open flag is plain `remember` too:
 * after process death it closes (its view model starts empty) rather than reopening blank.
 */
@Suppress("CyclomaticComplexMethod") // one branch per ProfileEvent; each only hands navigation on
@Composable
fun ProfileRoute(
    onOpenStore: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFart: (String) -> Unit,
    onOpenLog: () -> Unit,
    onOpenLists: (FollowTab) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = koinViewModel(),
    editViewModel: EditProfileViewModel = koinViewModel(),
) {
    var editOpen by remember { mutableStateOf(false) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnOpenStore by rememberUpdatedState(onOpenStore)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)
    val currentOnOpenFart by rememberUpdatedState(onOpenFart)
    val currentOnOpenLog by rememberUpdatedState(onOpenLog)
    val currentOnOpenLists by rememberUpdatedState(onOpenLists)
    var unlockTarget by remember { mutableStateOf<UnlockTarget.Item?>(null) }
    var isAllAccessOpen by remember { mutableStateOf(false) }
    // The tab is left by disposing this route (switchTab saves and restores state), so this runs once per visit.
    LaunchedEffect(viewModel) { viewModel.onAction(ProfileAction.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ProfileEvent.OpenStore -> currentOnOpenStore()
                ProfileEvent.OpenSettings -> currentOnOpenSettings()
                ProfileEvent.OpenAllAccess -> isAllAccessOpen = true
                is ProfileEvent.OpenLists -> currentOnOpenLists(event.tab)
                is ProfileEvent.OpenFart -> currentOnOpenFart(event.fartId)
                ProfileEvent.OpenLog -> currentOnOpenLog()
                is ProfileEvent.OpenUnlock -> unlockTarget = event.target
                ProfileEvent.OpenEditProfile -> {
                    editViewModel.onAction(EditProfileAction.Open)
                    editOpen = true
                }
                ProfileEvent.Linked -> snackbar.showSnackbar(getString(Res.string.link_card_success))
                ProfileEvent.LinkConflict -> snackbar.showSnackbar(getString(Res.string.link_card_conflict))
                is ProfileEvent.ShowMessage -> snackbar.showSnackbar(getString(event.error.messageResource()))
            }
        }
    }
    ProfileScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
    val editState by editViewModel.state.collectAsStateWithLifecycle()
    EditProfileHost(
        state = editState,
        onAction = editViewModel::onAction,
        events = editViewModel.events,
        open = editOpen,
        onClose = { editOpen = false },
        onOpenUnlock = { unlockTarget = it },
        snackbar = snackbar,
    )
    if (state.countrySheetOpen) {
        CountriesSheet(
            countries = state.stats?.countries.orEmpty(),
            onDismiss = { viewModel.onAction(ProfileAction.DismissCountries) },
        )
    }
    if (isAllAccessOpen) ProfileAllAccess(onClose = { isAllAccessOpen = false })
    unlockTarget?.let { target ->
        ProfileUnlockSheet(target, onClose = { unlockTarget = null }) {
            // From the edit sheet the unlocked avatar becomes its selection; from the Collection card it is worn.
            if (editOpen) editViewModel.onAction(EditProfileAction.AvatarUnlocked(it))
            if (!editOpen) viewModel.onAction(ProfileAction.AvatarUnlocked(it))
        }
    }
}

/** From the own supporter badge, so it opens as the subscriber's status page. */
@Composable
private fun ProfileAllAccess(onClose: () -> Unit) =
    AllAccessPaywall(AnalyticsEvent.PaywallSource.PROFILE, returnTo = UnlockHost.PROFILE, onClose = onClose)

@Composable
private fun ProfileUnlockSheet(target: UnlockTarget.Item, onClose: () -> Unit, onUnlock: (avatarId: String) -> Unit) =
    CosmeticUnlockSheet(
        target = target,
        host = UnlockHost.PROFILE,
        onDismiss = onClose,
        onUnlock = {
            onClose()
            onUnlock(it.id)
        },
    )

/** The Edit profile sheet and its one-time events: saved (close + snackbar), dismissed, or a locked avatar tapped. */
@Composable
private fun EditProfileHost(
    state: EditProfileState,
    onAction: (EditProfileAction) -> Unit,
    events: Flow<EditProfileEvent>,
    open: Boolean,
    onClose: () -> Unit,
    onOpenUnlock: (UnlockTarget.Item) -> Unit,
    snackbar: SnackbarHostState,
) {
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenUnlock by rememberUpdatedState(onOpenUnlock)
    LaunchedEffect(events) {
        events.collect { event ->
            when (event) {
                is EditProfileEvent.OpenUnlock -> currentOnOpenUnlock(event.target)
                is EditProfileEvent.Saved -> {
                    currentOnClose()
                    snackbar.showSnackbar(getString(Res.string.edit_profile_saved, event.name))
                }
                EditProfileEvent.Dismiss -> currentOnClose()
            }
        }
    }
    if (open) EditProfileSheet(state = state, onAction = onAction)
}

/**
 * One scroll (decision 1): identity → streak → stat cards → guest link card → Collection → "My farts", paged as the
 * list nears its end. Achievements and Tasks slot in above "My farts" post-launch.
 */
@Composable
fun ProfileScreen(
    state: ProfileState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    listState: LazyListState = rememberLazyListState(),
) {
    val currentOnAction by rememberUpdatedState(onAction)
    PagingTrigger(listState, state.history) { currentOnAction(ProfileAction.LoadMore) }
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item(key = "top") {
                FartTopBar(title = stringResource(Res.string.profile_title)) {
                    FartIconButton(
                        icon = SETTINGS_GLYPH,
                        contentDescription = stringResource(Res.string.profile_settings),
                        onClick = { onAction(ProfileAction.OpenSettings) },
                    )
                }
            }
            if (state.offline) {
                item(key = "offline") { OfflineBanner(text = stringResource(Res.string.profile_offline)) }
            }
            item(key = "header") {
                ProfileHeader(
                    header = state.header,
                    canEdit = state.canEdit,
                    onEdit = { onAction(ProfileAction.EditProfile) },
                    counts = state.counts,
                    onOpenLists = { onAction(ProfileAction.OpenLists(it)) },
                    onOpenAllAccess = { onAction(ProfileAction.OpenAllAccess) },
                )
            }
            if (state.nameResetNotice) {
                item(key = "name-notice") { NameResetNotice(onDismiss = { onAction(ProfileAction.DismissNameNotice) }) }
            }
            statsItems(state, onAction)
            if (state.canLink) {
                item(key = "link") {
                    LinkAccountCard(linking = state.linking, onLink = { onAction(ProfileAction.LinkGoogle) })
                }
            }
            state.collection?.let { collection ->
                item(key = "collection") {
                    LaunchedEffect(Unit) { currentOnAction(ProfileAction.CollectionShown) }
                    CollectionCard(
                        collection = collection,
                        onStore = { onAction(ProfileAction.CollectionStore) },
                        onUnlock = { onAction(ProfileAction.CollectionLocked(it)) },
                    )
                }
            }
            item(key = "history-title") { SectionHeader(title = stringResource(Res.string.profile_history_title)) }
            historyItems(state.history, onAction)
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

private fun LazyListScope.statsItems(state: ProfileState, onAction: (ProfileAction) -> Unit) {
    val stats = state.stats
    when {
        stats != null -> {
            item(key = "streak") { StreakBlock(stats) }
            item(key = "stats") { StatCards(stats, onOpenCountries = { onAction(ProfileAction.OpenCountries) }) }
        }
        state.statsFailed -> item(
            key = "stats-failed"
        ) { StatsFailed(onRetry = { onAction(ProfileAction.RetryStats) }) }
        else -> item(key = "stats-loading") { StatsSkeleton() }
    }
}

private fun LazyListScope.historyItems(history: HistoryState, onAction: (ProfileAction) -> Unit) {
    when {
        history.loading -> items(HISTORY_SKELETON_ROWS) {
            Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.huge + Spacing.sm))
        }
        history.firstFailed -> item(key = "history-failed") {
            HistoryRetry(
                message = stringResource(Res.string.profile_history_failed),
                onRetry = { onAction(ProfileAction.RetryHistory) },
            )
        }
        history.rows.isEmpty() -> item(key = "history-empty") {
            HistoryEmpty(onLogFirst = { onAction(ProfileAction.LogFirst) })
        }
        else -> {
            items(history.rows, key = { it.id }) { fart ->
                HistoryRow(
                    fart,
                    nowEpochMs = history.nowEpochMs,
                    onClick = { onAction(ProfileAction.FartTapped(fart.id)) }
                )
            }
            when {
                history.pageFailed -> item(key = "page-failed") {
                    HistoryRetry(
                        message = stringResource(Res.string.profile_history_page_failed),
                        onRetry = { onAction(ProfileAction.RetryPage) },
                    )
                }
                history.pageLoading -> item(key = "page-loading") {
                    LoadingState(Modifier.fillMaxWidth().padding(vertical = Spacing.md))
                }
            }
        }
    }
}

private val previewHeader = ProfileHeaderState(
    loaded = true,
    displayName = "Gassy Gecko 42",
    avatarId = "avatar_free_bean",
    avatarName = "Bean Bandit",
)

@Preview
@Composable
private fun ProfileSupporterPreview() = FartMapTheme {
    ProfileScreen(activeState.copy(header = previewHeader.copy(isSupporter = true)), onAction = {})
}

private val previewStats = ProfileStats(
    streak = 5,
    best = 9,
    hint = StreakHint.NONE,
    farts = 128,
    reactions = 340,
    countryCount = 4,
    countries = listOf("TR", "FR", "DE", "US"),
)

private val previewCollection = CollectionPreview(
    ownedCount = 2,
    totalCount = 24,
    remaining = 22,
    tiles = listOf(
        CollectionTileItem("avatar_free_bean", "Bean Bandit", worn = true, locked = false),
        CollectionTileItem("avatar_free_cloud", "Cloud Nine", worn = false, locked = false),
        CollectionTileItem("avatar_gas_monarch", "The Gas Monarch", worn = false, locked = true),
        CollectionTileItem("avatar_wind_wizard", "Wind Wizard", worn = false, locked = true),
    ),
)

@Suppress("MagicNumber") // preview sample data
private val previewRows = listOf(
    MapFart(
        id = "f1", authorUid = "u1", lat = 0.0, lng = 0.0, flavorLevel = 3, timestampEpochMs = 0,
        visibility = VisibilityMode.PUBLIC, description = "Elevator, floor 9. I regret nothing.", intensity = 0.72,
        reactionCount = 12, avatarId = "avatar_free_bean",
    ),
    MapFart(
        id = "f2", authorUid = "u1", lat = 0.0, lng = 0.0, flavorLevel = 4, timestampEpochMs = 0,
        visibility = VisibilityMode.FOLLOWERS, description = "Ferry queue incident", intensity = 0.9, reactionCount = 4,
    ),
)

private val activeState = ProfileState(
    header = previewHeader,
    stats = previewStats,
    collection = previewCollection,
    history = HistoryState(rows = previewRows, loading = false, nowEpochMs = 7_200_000),
)

/**
 * Near the end: the next page. Keyed on the rows and paging flags too, so a page that still ends on screen (or adds
 * nothing new) asks again once the last request settles. The ViewModel ignores a request it can't serve.
 */
@Composable
internal fun PagingTrigger(listState: LazyListState, history: HistoryState, onLoadMore: () -> Unit) {
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - LOAD_AHEAD
        }
    }
    LaunchedEffect(history.rows.size, history.pageLoading, history.endReached, nearEnd) {
        if (nearEnd) currentOnLoadMore()
    }
}

@Preview
@Composable
private fun ProfileScreenLoadingPreview() = FartMapTheme { ProfileScreen(ProfileState(), {}) }

@Preview
@Composable
private fun ProfileScreenActivePreview() = FartMapTheme { ProfileScreen(activeState, {}) }

@Preview
@Composable
private fun ProfileScreenNewGuestPreview() = FartMapTheme {
    ProfileScreen(
        activeState.copy(
            canLink = true,
            stats = previewStats.copy(
                streak = 0,
                best = 0,
                hint = StreakHint.NEW,
                farts = 0,
                reactions = 0,
                countryCount = 0
            ),
            history = HistoryState(loading = false),
        ),
        {},
    )
}

@Preview
@Composable
private fun ProfileScreenFailedPreview() = FartMapTheme {
    ProfileScreen(
        activeState.copy(
            stats = null,
            statsFailed = true,
            offline = true,
            history = activeState.history.copy(pageFailed = true),
        ),
        {},
    )
}
