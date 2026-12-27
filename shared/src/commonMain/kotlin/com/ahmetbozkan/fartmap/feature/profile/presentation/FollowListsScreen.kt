package com.ahmetbozkan.fartmap.feature.profile.presentation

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.lists_action_failed_1
import com.ahmetbozkan.fartmap.resources.lists_action_failed_2
import com.ahmetbozkan.fartmap.resources.lists_action_failed_3
import com.ahmetbozkan.fartmap.resources.lists_approve
import com.ahmetbozkan.fartmap.resources.lists_approve_cd
import com.ahmetbozkan.fartmap.resources.lists_decline
import com.ahmetbozkan.fartmap.resources.lists_decline_cd
import com.ahmetbozkan.fartmap.resources.lists_failed_1
import com.ahmetbozkan.fartmap.resources.lists_failed_2
import com.ahmetbozkan.fartmap.resources.lists_failed_3
import com.ahmetbozkan.fartmap.resources.lists_failed_title
import com.ahmetbozkan.fartmap.resources.lists_followers_empty_1
import com.ahmetbozkan.fartmap.resources.lists_followers_empty_2
import com.ahmetbozkan.fartmap.resources.lists_followers_empty_3
import com.ahmetbozkan.fartmap.resources.lists_followers_empty_title
import com.ahmetbozkan.fartmap.resources.lists_following_empty_1
import com.ahmetbozkan.fartmap.resources.lists_following_empty_2
import com.ahmetbozkan.fartmap.resources.lists_following_empty_3
import com.ahmetbozkan.fartmap.resources.lists_following_empty_title
import com.ahmetbozkan.fartmap.resources.lists_loading
import com.ahmetbozkan.fartmap.resources.lists_needs_connection
import com.ahmetbozkan.fartmap.resources.lists_open_person
import com.ahmetbozkan.fartmap.resources.lists_remove
import com.ahmetbozkan.fartmap.resources.lists_remove_body
import com.ahmetbozkan.fartmap.resources.lists_remove_cd
import com.ahmetbozkan.fartmap.resources.lists_remove_confirm
import com.ahmetbozkan.fartmap.resources.lists_remove_title
import com.ahmetbozkan.fartmap.resources.lists_request_sub
import com.ahmetbozkan.fartmap.resources.lists_requests_header
import com.ahmetbozkan.fartmap.resources.lists_show_off
import com.ahmetbozkan.fartmap.resources.lists_show_on_adult
import com.ahmetbozkan.fartmap.resources.lists_show_on_teen
import com.ahmetbozkan.fartmap.resources.lists_show_title
import com.ahmetbozkan.fartmap.resources.lists_tab_followers
import com.ahmetbozkan.fartmap.resources.lists_tab_followers_plain
import com.ahmetbozkan.fartmap.resources.lists_tab_following
import com.ahmetbozkan.fartmap.resources.lists_tab_following_plain
import com.ahmetbozkan.fartmap.resources.lists_their_empty_1
import com.ahmetbozkan.fartmap.resources.lists_their_empty_2
import com.ahmetbozkan.fartmap.resources.lists_their_empty_3
import com.ahmetbozkan.fartmap.resources.lists_their_empty_title
import com.ahmetbozkan.fartmap.resources.lists_their_title
import com.ahmetbozkan.fartmap.resources.lists_young_fans
import com.ahmetbozkan.fartmap.resources.lists_young_fans_body
import com.ahmetbozkan.fartmap.resources.profile_name_loading
import com.ahmetbozkan.fartmap.resources.profile_offline
import com.ahmetbozkan.fartmap.resources.state_retry
import com.ahmetbozkan.fartmap.resources.user_cancel_request_body
import com.ahmetbozkan.fartmap.resources.user_cancel_request_confirm
import com.ahmetbozkan.fartmap.resources.user_cancel_request_keep
import com.ahmetbozkan.fartmap.resources.user_cancel_request_title
import com.ahmetbozkan.fartmap.resources.user_following_button
import com.ahmetbozkan.fartmap.resources.user_following_cd
import com.ahmetbozkan.fartmap.resources.user_requested
import com.ahmetbozkan.fartmap.resources.user_requested_cd
import com.ahmetbozkan.fartmap.resources.user_unfollow_body
import com.ahmetbozkan.fartmap.resources.user_unfollow_cancel
import com.ahmetbozkan.fartmap.resources.user_unfollow_confirm
import com.ahmetbozkan.fartmap.resources.user_unfollow_title
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private val followersEmpty =
    listOf(Res.string.lists_followers_empty_1, Res.string.lists_followers_empty_2, Res.string.lists_followers_empty_3)
private val followingEmpty =
    listOf(Res.string.lists_following_empty_1, Res.string.lists_following_empty_2, Res.string.lists_following_empty_3)
private val theirEmpty =
    listOf(Res.string.lists_their_empty_1, Res.string.lists_their_empty_2, Res.string.lists_their_empty_3)
private val failedLines = listOf(Res.string.lists_failed_1, Res.string.lists_failed_2, Res.string.lists_failed_3)
private val actionFailedLines =
    listOf(Res.string.lists_action_failed_1, Res.string.lists_action_failed_2, Res.string.lists_action_failed_3)

private const val SKELETON_ROWS = 5
private const val FOLLOWING_GLYPH = "✓"
private const val REQUESTED_GLYPH = "⏳"
private const val YOUNG_FANS_GLYPH = "🧃"

private fun pick(pool: List<StringResource>, seed: Int): StringResource = pool[seed.mod(pool.size)]

/**
 * The lists page, pushed over the current tab (`18-other-profiles/screens/follow-lists.md`). [theirUid] empty = my two
 * tabs, opened on [tab]; otherwise their opted-in Following list. [onOpenProfile] opens a row's person.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun FollowListsHost(
    theirUid: String,
    tab: FollowTab,
    onClose: () -> Unit,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FollowListsViewModel = koinViewModel { parametersOf(theirUid, tab) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenProfile by rememberUpdatedState(onOpenProfile)
    BackHandler { viewModel.onAction(FollowListsAction.Back) }
    LaunchedEffect(viewModel) { viewModel.onAction(FollowListsAction.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                FollowListsEvent.Close -> currentOnClose()
                is FollowListsEvent.OpenProfile -> currentOnOpenProfile(event.uid)
                // Launched, so a showing snackbar never holds back the collector.
                FollowListsEvent.NeedsConnection ->
                    launch { snackbar.showSnackbar(getString(Res.string.lists_needs_connection)) }
                is FollowListsEvent.ActionFailed -> launch {
                    val result = snackbar.showSnackbar(
                        message = getString(pick(actionFailedLines, state.seed)),
                        actionLabel = getString(Res.string.state_retry),
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onAction(event.retry)
                }
            }
        }
    }
    FollowListsScreen(state = state, onAction = viewModel::onAction, modifier = modifier, snackbarHostState = snackbar)
}

/** My lists as two tabs (tap or swipe), or their Following list alone (decisions 1 and 7). */
@Composable
fun FollowListsScreen(
    state: FollowListsState,
    onAction: (FollowListsAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            val name = state.ownerName ?: stringResource(Res.string.profile_name_loading)
            val title = if (state.mine) name else stringResource(Res.string.lists_their_title, name)
            FartTopBar(
                title = title,
                onBack = { onAction(FollowListsAction.Back) },
                modifier = Modifier.padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
            )
            if (state.offline) {
                OfflineBanner(text = stringResource(Res.string.profile_offline))
            }
            if (state.mine) MyLists(state, onAction) else TheirList(state, onAction)
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
    ConfirmOverlay(state.confirm, onAction)
}

@Composable
private fun MyLists(state: FollowListsState, onAction: (FollowListsAction) -> Unit) {
    val tabs = FollowTab.entries
    val pager = rememberPagerState(initialPage = tabs.indexOf(state.tab)) { tabs.size }
    val currentOnAction by rememberUpdatedState(onAction)
    // The ViewModel owns the tab; the pager follows it, and a swipe reports back.
    val page = tabs.indexOf(state.tab)
    LaunchedEffect(page) { if (pager.currentPage != page) pager.animateScrollToPage(page) }
    LaunchedEffect(pager) {
        // Only a page the pager came to rest on, so a tap mid-animation never bounces the tab back.
        snapshotFlow { if (pager.isScrollInProgress) null else pager.settledPage }
            .filterNotNull()
            .distinctUntilChanged()
            .collect { currentOnAction(FollowListsAction.SelectTab(tabs[it])) }
    }
    PrimaryTabRow(selectedTabIndex = page) {
        tabs.forEach { tab ->
            Tab(
                selected = state.tab == tab,
                onClick = { onAction(FollowListsAction.SelectTab(tab)) },
                text = { Text(tabLabel(tab, state)) },
            )
        }
    }
    HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
        when (tabs[page]) {
            FollowTab.FOLLOWERS -> FollowersPage(state, onAction)
            FollowTab.FOLLOWING -> FollowingPage(state, onAction)
        }
    }
}

@Composable
private fun tabLabel(tab: FollowTab, state: FollowListsState): String = when (tab) {
    FollowTab.FOLLOWERS -> state.followerCount?.let { pluralStringResource(Res.plurals.lists_tab_followers, it, it) }
        ?: stringResource(Res.string.lists_tab_followers_plain)
    FollowTab.FOLLOWING -> state.followingCount?.let { pluralStringResource(Res.plurals.lists_tab_following, it, it) }
        ?: stringResource(Res.string.lists_tab_following_plain)
}

@Composable
private fun ListColumn(content: LazyListScope.() -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
        content = content,
    )
}

/** My Followers: a teen's requests on top, then rows with Remove, then an adult's young fans (decisions 3–5). */
@Composable
private fun FollowersPage(state: FollowListsState, onAction: (FollowListsAction) -> Unit) {
    ListColumn {
        if (state.requests.isNotEmpty()) {
            item(key = "requests-header") {
                Text(
                    text = pluralStringResource(
                        Res.plurals.lists_requests_header,
                        state.requests.size,
                        state.requests.size
                    )
                        .displayCaps(),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.sm, bottom = Spacing.xs),
                )
            }
            items(state.requests, key = { "request-${it.uid}" }) { row -> RequestRow(row, onAction) }
        }
        listItems(
            list = state.followers,
            empty = if (state.requests.isEmpty()) Res.string.lists_followers_empty_title to pick(followersEmpty, state.seed) else null,
            onAction = onAction,
        ) { row -> RemoveButton(row, onAction) }
        if (!state.followers.loading && !state.followers.failed && state.youngFans > 0) {
            item(key = "young-fans") { YoungFans(state.youngFans) }
        }
    }
}

/** My Following: the switch, then Following / Requested rows (decision 6). */
@Composable
private fun FollowingPage(state: FollowListsState, onAction: (FollowListsAction) -> Unit) {
    ListColumn {
        item(key = "switch") { ShowWhoIFollow(state.showWhoIFollow, state.viewerTeen, onAction) }
        listItems(
            list = state.following,
            empty = Res.string.lists_following_empty_title to pick(followingEmpty, state.seed),
            onAction = onAction,
        ) { row -> FollowingButton(row, onAction) }
    }
}

/** Their Following: rows only (decision 7). */
@Composable
private fun TheirList(state: FollowListsState, onAction: (FollowListsAction) -> Unit) {
    ListColumn {
        listItems(
            list = state.following,
            empty = Res.string.lists_their_empty_title to pick(theirEmpty, state.seed),
            onAction = onAction,
            end = null,
        )
    }
}

/** A list's rows, or its loading, failed or empty state ([empty] null: show nothing when empty). */
private fun LazyListScope.listItems(
    list: PeopleList,
    empty: Pair<StringResource, StringResource>?,
    onAction: (FollowListsAction) -> Unit,
    end: (@Composable (PersonRow) -> Unit)?,
) {
    when {
        list.loading -> item(key = "loading") { LoadingRows() }
        list.failed -> item(key = "failed") { FailedList(onAction) }
        list.rows.isEmpty() -> empty?.let { (title, body) ->
            item(key = "empty") {
                EmptyState(
                    title = stringResource(title),
                    body = stringResource(body),
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.huge),
                )
            }
        }
        else -> items(list.rows, key = { it.uid }) { row -> PersonItem(row, onAction, end) }
    }
}

/** Avatar + name; the row opens their profile (decision 2), the button at the end acts on it. */
@Composable
private fun PersonItem(row: PersonRow, onAction: (FollowListsAction) -> Unit, end: (@Composable (PersonRow) -> Unit)?) {
    val openLabel = stringResource(Res.string.lists_open_person)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget + Spacing.sm)
            .clickable(role = Role.Button, onClickLabel = openLabel) { onAction(FollowListsAction.OpenPerson(row.uid)) }
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = avatarArt(row.avatarId),
            size = AvatarScale.Small,
            modifier = Modifier.clearAndSetSemantics {}
        )
        Text(
            text = row.displayName ?: stringResource(Res.string.profile_name_loading),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        end?.invoke(row)
    }
}

@Composable
private fun RemoveButton(row: PersonRow, onAction: (FollowListsAction) -> Unit) {
    val label = stringResource(Res.string.lists_remove_cd, row.displayName.orEmpty())
    FartButton(
        text = stringResource(Res.string.lists_remove),
        onClick = { onAction(FollowListsAction.RemoveTapped(row.uid)) },
        variant = ButtonVariant.Secondary,
        loading = row.busy,
        modifier = Modifier.semantics { contentDescription = label },
    )
}

@Composable
private fun FollowingButton(row: PersonRow, onAction: (FollowListsAction) -> Unit) {
    val name = row.displayName.orEmpty()
    val label = stringResource(if (row.requested) Res.string.user_requested_cd else Res.string.user_following_cd, name)
    FartButton(
        text = stringResource(if (row.requested) Res.string.user_requested else Res.string.user_following_button),
        onClick = { onAction(FollowListsAction.FollowingTapped(row.uid)) },
        variant = ButtonVariant.Tonal,
        loading = row.busy,
        leading = if (row.requested) REQUESTED_GLYPH else FOLLOWING_GLYPH,
        modifier = Modifier.semantics { contentDescription = label },
    )
}

/** A teen's pending request (decision 4): Approve adds them; Decline is silent, no confirm. */
@Composable
private fun RequestRow(row: PersonRow, onAction: (FollowListsAction) -> Unit) {
    val name = row.displayName.orEmpty()
    val approveLabel = stringResource(Res.string.lists_approve_cd, name)
    val declineLabel = stringResource(Res.string.lists_decline_cd, name)
    Column(modifier = Modifier.fillMaxWidth()) {
        PersonItem(row, onAction, end = null)
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.lists_request_sub),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FartButton(
                text = stringResource(Res.string.lists_decline),
                onClick = { onAction(FollowListsAction.Decline(row.uid)) },
                variant = ButtonVariant.Text,
                enabled = !row.busy,
                modifier = Modifier.semantics { contentDescription = declineLabel },
            )
            FartButton(
                text = stringResource(Res.string.lists_approve),
                onClick = { onAction(FollowListsAction.Approve(row.uid)) },
                loading = row.busy,
                modifier = Modifier.semantics { contentDescription = approveLabel },
            )
        }
    }
}

/** An adult's anonymous teen fans (decision 5): a count only, no names, no links. */
@Composable
private fun YoungFans(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.md).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = AvatarArt.Glyph(YOUNG_FANS_GLYPH),
            size = AvatarScale.Small,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Column {
            Text(
                text = pluralStringResource(Res.plurals.lists_young_fans, count, count),
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                text = stringResource(Res.string.lists_young_fans_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** ADR-0012's switch; the whole row toggles and reads as a switch. The explainer says who can see the list. */
@Composable
private fun ShowWhoIFollow(on: Boolean, teen: Boolean, onAction: (FollowListsAction) -> Unit) {
    val body = when {
        !on -> Res.string.lists_show_off
        teen -> Res.string.lists_show_on_teen
        else -> Res.string.lists_show_on_adult
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.sm)
            .heightIn(min = Spacing.minTouchTarget)
            .toggleable(value = on, role = Role.Switch) { onAction(FollowListsAction.SetShowWhoIFollow(it)) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = stringResource(Res.string.lists_show_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xxs),
            )
        }
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
private fun LoadingRows() {
    val loading = stringResource(Res.string.lists_loading)
    Column(
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        repeat(SKELETON_ROWS) { Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget + Spacing.sm)) }
    }
}

@Composable
private fun FailedList(onAction: (FollowListsAction) -> Unit) {
    EmptyState(
        title = stringResource(Res.string.lists_failed_title),
        body = stringResource(pick(failedLines, 0)),
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.huge),
        action = {
            FartButton(text = stringResource(Res.string.state_retry), onClick = { onAction(FollowListsAction.Retry) })
        },
    )
}

/** Remove, Unfollow or Cancel request (decisions 3 and 6): silent to the other person. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConfirmOverlay(confirm: ListConfirm?, onAction: (FollowListsAction) -> Unit) {
    confirm ?: return
    val copy = when (confirm) {
        is ListConfirm.Remove -> ConfirmCopy(
            stringResource(Res.string.lists_remove_title, confirm.name),
            Res.string.lists_remove_body,
            Res.string.lists_remove_confirm,
            Res.string.user_unfollow_cancel,
        )
        is ListConfirm.Unfollow -> ConfirmCopy(
            stringResource(Res.string.user_unfollow_title, confirm.name),
            Res.string.user_unfollow_body,
            Res.string.user_unfollow_confirm,
            Res.string.user_unfollow_cancel,
        )
        is ListConfirm.CancelRequest -> ConfirmCopy(
            stringResource(Res.string.user_cancel_request_title),
            Res.string.user_cancel_request_body,
            Res.string.user_cancel_request_confirm,
            Res.string.user_cancel_request_keep,
        )
    }
    FartBottomSheet(onDismiss = { onAction(FollowListsAction.DismissConfirm) }) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(text = copy.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = stringResource(copy.body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FartButton(
                text = stringResource(copy.action),
                onClick = { onAction(FollowListsAction.ConfirmChange) },
                variant = ButtonVariant.Destructive,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            )
            FartButton(
                text = stringResource(copy.cancel),
                onClick = { onAction(FollowListsAction.DismissConfirm) },
                variant = ButtonVariant.Text,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private data class ConfirmCopy(
    val title: String,
    val body: StringResource,
    val action: StringResource,
    val cancel: StringResource,
)

// ---- Previews ----

private val previewPeople = listOf(
    PersonRow("u1", "Zesty Tuba 12", "avatar_gas_monarch"),
    PersonRow("u2", "Gusty Baron 88", "avatar_free_bean"),
    PersonRow("u3", "Beany Boom 7", null),
)

private val previewMine = FollowListsState(
    ownerName = "Gusty Baron 88",
    followers = PeopleList(loading = false, rows = previewPeople),
    following = PeopleList(loading = false, rows = previewPeople.mapIndexed { i, row -> row.copy(requested = i == 0) }),
    youngFans = 3,
    followerCount = 6,
    followingCount = 3,
)

@Preview
@Composable
private fun FollowListsFollowersPreview() = FartMapTheme { FollowListsScreen(previewMine, {}) }

@Preview
@Composable
private fun FollowListsTeenRequestsPreview() = FartMapTheme {
    FollowListsScreen(previewMine.copy(requests = listOf(PersonRow("r1", "Bubbly Comet 23")), youngFans = 0), {})
}

@Preview
@Composable
private fun FollowListsFollowingPreview() = FartMapTheme {
    FollowListsScreen(previewMine.copy(tab = FollowTab.FOLLOWING, showWhoIFollow = true), {})
}

@Preview
@Composable
private fun FollowListsTheirsPreview() = FartMapTheme {
    FollowListsScreen(
        FollowListsState(mine = false, ownerName = "Zesty Tuba 12", following = previewMine.followers),
        {}
    )
}

@Preview
@Composable
private fun FollowListsEmptyPreview() = FartMapTheme {
    FollowListsScreen(FollowListsState(ownerName = "Gusty Baron 88", followers = PeopleList(loading = false)), {})
}

@Preview
@Composable
private fun FollowListsLoadingPreview() = FartMapTheme {
    FollowListsScreen(
        FollowListsState(ownerName = "Gusty Baron 88"),
        {}
    )
}

@Preview
@Composable
private fun FollowListsFailedPreview() = FartMapTheme {
    FollowListsScreen(
        FollowListsState(ownerName = "Gusty Baron 88", followers = PeopleList(loading = false, failed = true)),
        {}
    )
}

@Preview
@Composable
private fun FollowListsOfflinePreview() = FartMapTheme { FollowListsScreen(previewMine.copy(offline = true), {}) }
