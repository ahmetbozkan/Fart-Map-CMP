package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.SectionHeader
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.presentation.fart.BlockUserDialog
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyAction
import com.ahmetbozkan.fartmap.core.presentation.fart.FartSafetyState
import com.ahmetbozkan.fartmap.core.presentation.fart.ReportReasonSheet
import com.ahmetbozkan.fartmap.core.presentation.fart.SafetyStep
import com.ahmetbozkan.fartmap.core.presentation.fart.UnblockUserDialog
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.blocked_unblock
import com.ahmetbozkan.fartmap.resources.blocked_unblocked
import com.ahmetbozkan.fartmap.resources.blocked_unknown_name
import com.ahmetbozkan.fartmap.resources.lists_open_their_following
import com.ahmetbozkan.fartmap.resources.profile_history_page_failed
import com.ahmetbozkan.fartmap.resources.profile_offline
import com.ahmetbozkan.fartmap.resources.state_retry
import com.ahmetbozkan.fartmap.resources.user_avatar_cd
import com.ahmetbozkan.fartmap.resources.user_back
import com.ahmetbozkan.fartmap.resources.user_block_body
import com.ahmetbozkan.fartmap.resources.user_block_title
import com.ahmetbozkan.fartmap.resources.user_blocked_body
import com.ahmetbozkan.fartmap.resources.user_cancel_request_body
import com.ahmetbozkan.fartmap.resources.user_cancel_request_confirm
import com.ahmetbozkan.fartmap.resources.user_cancel_request_keep
import com.ahmetbozkan.fartmap.resources.user_cancel_request_title
import com.ahmetbozkan.fartmap.resources.user_failed_body_1
import com.ahmetbozkan.fartmap.resources.user_failed_body_2
import com.ahmetbozkan.fartmap.resources.user_failed_body_3
import com.ahmetbozkan.fartmap.resources.user_failed_title
import com.ahmetbozkan.fartmap.resources.user_farts_empty_1
import com.ahmetbozkan.fartmap.resources.user_farts_empty_2
import com.ahmetbozkan.fartmap.resources.user_farts_empty_3
import com.ahmetbozkan.fartmap.resources.user_farts_failed
import com.ahmetbozkan.fartmap.resources.user_farts_friends_only
import com.ahmetbozkan.fartmap.resources.user_follow
import com.ahmetbozkan.fartmap.resources.user_follow_cd
import com.ahmetbozkan.fartmap.resources.user_follow_failed_1
import com.ahmetbozkan.fartmap.resources.user_follow_failed_2
import com.ahmetbozkan.fartmap.resources.user_follow_failed_3
import com.ahmetbozkan.fartmap.resources.user_follow_offline
import com.ahmetbozkan.fartmap.resources.user_following_button
import com.ahmetbozkan.fartmap.resources.user_following_cd
import com.ahmetbozkan.fartmap.resources.user_gone_body
import com.ahmetbozkan.fartmap.resources.user_gone_title
import com.ahmetbozkan.fartmap.resources.user_loading
import com.ahmetbozkan.fartmap.resources.user_look_close
import com.ahmetbozkan.fartmap.resources.user_look_free
import com.ahmetbozkan.fartmap.resources.user_look_free_body
import com.ahmetbozkan.fartmap.resources.user_look_owned
import com.ahmetbozkan.fartmap.resources.user_look_owned_body
import com.ahmetbozkan.fartmap.resources.user_look_premium
import com.ahmetbozkan.fartmap.resources.user_look_premium_body
import com.ahmetbozkan.fartmap.resources.user_look_store
import com.ahmetbozkan.fartmap.resources.user_look_wear
import com.ahmetbozkan.fartmap.resources.user_look_wearing_body
import com.ahmetbozkan.fartmap.resources.user_look_worn
import com.ahmetbozkan.fartmap.resources.user_menu_block
import com.ahmetbozkan.fartmap.resources.user_menu_report
import com.ahmetbozkan.fartmap.resources.user_more
import com.ahmetbozkan.fartmap.resources.user_nothing_public
import com.ahmetbozkan.fartmap.resources.user_report_body
import com.ahmetbozkan.fartmap.resources.user_report_title
import com.ahmetbozkan.fartmap.resources.user_request
import com.ahmetbozkan.fartmap.resources.user_request_cd
import com.ahmetbozkan.fartmap.resources.user_requested
import com.ahmetbozkan.fartmap.resources.user_requested_cd
import com.ahmetbozkan.fartmap.resources.user_their_farts
import com.ahmetbozkan.fartmap.resources.user_unfollow_body
import com.ahmetbozkan.fartmap.resources.user_unfollow_cancel
import com.ahmetbozkan.fartmap.resources.user_unfollow_confirm
import com.ahmetbozkan.fartmap.resources.user_unfollow_title
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

private const val MORE_GLYPH = "⋯"
private const val FOLLOW_GLYPH = "➕"
private const val REQUEST_GLYPH = "🙋"
private const val REQUESTED_GLYPH = "⏳"
private const val FOLLOWING_GLYPH = "✓"
private const val STORE_GLYPH = "🛍️"
private const val WEAR_GLYPH = "😎"
private const val SKELETON_ROWS = 3

private val emptyLines =
    listOf(Res.string.user_farts_empty_1, Res.string.user_farts_empty_2, Res.string.user_farts_empty_3)
private val failedLines =
    listOf(Res.string.user_failed_body_1, Res.string.user_failed_body_2, Res.string.user_failed_body_3)
private val followFailedLines =
    listOf(Res.string.user_follow_failed_1, Res.string.user_follow_failed_2, Res.string.user_follow_failed_3)

/** One line of [pool], stable for [seed] (this person), so it doesn't change on every recomposition. */
private fun line(pool: List<StringResource>, seed: Int): StringResource = pool[seed.mod(pool.size)]

/**
 * Someone's profile, pushed over the current tab (`18-other-profiles/screens/someone-profile.md`). Collects the
 * ViewModel (one per back-stack entry), shows its snackbars and hands navigation to the shell: [onClose] (Back),
 * [onOpenFart] (a row → the Map tab; Back comes back here) and [onOpenStore] ("See in Store").
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun UserProfileHost(
    uid: String,
    source: AnalyticsEvent.ProfileSource,
    returning: Boolean,
    onClose: () -> Unit,
    onOpenFart: (String) -> Unit,
    onOpenStore: (String) -> Unit,
    onOpenFollowing: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: UserProfileViewModel = koinViewModel { parametersOf(uid, source, !returning) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenFart by rememberUpdatedState(onOpenFart)
    val currentOnOpenStore by rememberUpdatedState(onOpenStore)
    val currentOnOpenFollowing by rememberUpdatedState(onOpenFollowing)
    BackHandler { viewModel.onAction(UserProfileAction.Back) }
    LaunchedEffect(viewModel) { viewModel.onAction(UserProfileAction.Refresh) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                UserProfileEvent.Close -> currentOnClose()
                is UserProfileEvent.OpenFart -> currentOnOpenFart(event.fartId)
                is UserProfileEvent.OpenStore -> currentOnOpenStore(event.avatarId)
                UserProfileEvent.OpenFollowing -> currentOnOpenFollowing()
                // Launched, so a showing snackbar never holds back the collector.
                is UserProfileEvent.FollowFailed -> launch {
                    val message = if (event.error == AppError.NetworkUnavailable) {
                        Res.string.user_follow_offline
                    } else {
                        line(followFailedLines, state.streakSeed)
                    }
                    val result = snackbar.showSnackbar(
                        message = getString(message),
                        actionLabel = if (event.canRetry) getString(Res.string.state_retry) else null,
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onAction(UserProfileAction.FollowTapped)
                }
                UserProfileEvent.LookWorn -> launch { snackbar.showSnackbar(getString(Res.string.user_look_worn)) }
                UserProfileEvent.Unblocked -> launch { snackbar.showSnackbar(getString(Res.string.blocked_unblocked)) }
                is UserProfileEvent.ShowMessage ->
                    launch { snackbar.showSnackbar(getString(event.error.messageResource())) }
            }
        }
    }
    UserProfileScreen(state = state, onAction = viewModel::onAction, modifier = modifier, snackbarHostState = snackbar)
}

/**
 * Mirrors My profile (decision 1): identity → counts → Follow → streak → stat cards → "Their farts", paged as the list
 * nears its end. The other page states (loading, failed, not available, blocked) replace the scroll.
 */
@Composable
fun UserProfileScreen(
    state: UserProfileState,
    onAction: (UserProfileAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    listState: LazyListState = rememberLazyListState(),
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (state.page) {
            UserProfilePage.READY -> ReadyContent(state, onAction, listState)
            else -> Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
            ) {
                FartTopBar(title = "", onBack = { onAction(UserProfileAction.Back) }) {
                    if (state.page == UserProfilePage.BLOCKED) MoreMenu(onAction, canBlock = false)
                }
                when (state.page) {
                    UserProfilePage.LOADING -> LoadingContent()
                    UserProfilePage.FAILED -> FailedContent(state.streakSeed, onAction)
                    UserProfilePage.NOT_AVAILABLE -> GoneContent(onAction)
                    UserProfilePage.BLOCKED -> BlockedContent(state.header, onAction)
                    UserProfilePage.READY -> Unit
                }
            }
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
    UserProfileOverlays(state, onAction)
}

@Composable
private fun ReadyContent(state: UserProfileState, onAction: (UserProfileAction) -> Unit, listState: LazyListState) {
    val currentOnAction by rememberUpdatedState(onAction)
    PagingTrigger(listState, state.farts) { currentOnAction(UserProfileAction.LoadMore) }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        item(key = "top") {
            FartTopBar(title = "", onBack = { onAction(UserProfileAction.Back) }) { MoreMenu(onAction) }
        }
        if (state.offline) {
            item(key = "offline") { OfflineBanner(text = stringResource(Res.string.profile_offline)) }
        }
        item(key = "header") {
            UserHeader(
                header = state.header,
                counts = state.counts,
                onAvatar = { onAction(UserProfileAction.AvatarTapped) },
                onFollowing = if (state.followingOpen) ({ onAction(UserProfileAction.OpenFollowing) }) else null,
            ) {
                FollowButtonRow(state.button, state.followBusy, state.header.displayName.orEmpty()) {
                    onAction(UserProfileAction.FollowTapped)
                }
            }
        }
        statsItems(state, onAction)
        item(key = "farts-title") { SectionHeader(title = stringResource(Res.string.user_their_farts)) }
        fartsItems(state, onAction)
    }
}

/** ⋯ → Report or Block (decision 8); only Report for someone already blocked. The open flag is plain UI state. */
@Composable
private fun MoreMenu(onAction: (UserProfileAction) -> Unit, canBlock: Boolean = true) {
    var open by remember { mutableStateOf(false) }
    Box {
        FartIconButton(icon = MORE_GLYPH, contentDescription = stringResource(Res.string.user_more), onClick = {
            open = true
        })
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.user_menu_report)) },
                onClick = {
                    open = false
                    onAction(UserProfileAction.OpenReport)
                },
            )
            if (canBlock) {
                DropdownMenuItem(
                    text = {
                        Text(stringResource(Res.string.user_menu_block), color = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        open = false
                        onAction(UserProfileAction.OpenBlock)
                    },
                )
            }
        }
    }
}

/**
 * Avatar (tap → "Get this look"), name, "N followers · M following" once the counts arrive, then [follow]: the small
 * Follow button sits in the header, like the own profile's Edit button.
 */
@Composable
private fun UserHeader(
    header: ProfileHeaderState,
    counts: FollowCounts?,
    onAvatar: () -> Unit,
    onFollowing: (() -> Unit)?,
    follow: @Composable () -> Unit,
) {
    val name = header.displayName.orEmpty()
    val avatarLabel = stringResource(Res.string.user_avatar_cd, name)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Avatar(
            content = avatarArt(header.avatarId),
            size = AvatarScale.Large,
            modifier = Modifier
                .clickable(role = Role.Button, onClickLabel = avatarLabel, onClick = onAvatar)
                .semantics { contentDescription = avatarLabel },
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (header.isSupporter) SupporterBadge(onClick = null)
            if (counts != null) {
                val openLabel = stringResource(Res.string.lists_open_their_following)
                // Followers is never tappable on someone else's profile (decision 5).
                FollowCountsLine(counts, onFollowing = onFollowing?.let { openLabel to it })
            }
            follow()
        }
    }
}

/**
 * The Follow button (decision 2), small and in the header (issue #123), with its state and the person in the
 * screen-reader label (decision 15).
 */
@Composable
private fun FollowButtonRow(button: FollowButton, busy: Boolean, name: String, onClick: () -> Unit) {
    val look = when (button) {
        FollowButton.FOLLOW ->
            FollowLook(Res.string.user_follow, FOLLOW_GLYPH, ButtonVariant.Primary, Res.string.user_follow_cd)
        FollowButton.REQUEST ->
            FollowLook(Res.string.user_request, REQUEST_GLYPH, ButtonVariant.Primary, Res.string.user_request_cd)
        FollowButton.REQUESTED ->
            FollowLook(Res.string.user_requested, REQUESTED_GLYPH, ButtonVariant.Tonal, Res.string.user_requested_cd)
        FollowButton.FOLLOWING ->
            FollowLook(
                Res.string.user_following_button,
                FOLLOWING_GLYPH,
                ButtonVariant.Tonal,
                Res.string.user_following_cd
            )
        FollowButton.HIDDEN -> return
    }
    val label = stringResource(look.description, name)
    FartButton(
        text = stringResource(look.text),
        onClick = onClick,
        variant = look.variant,
        loading = busy,
        leading = look.glyph,
        size = ButtonSize.Small,
        modifier = Modifier
            .padding(top = Spacing.xs)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Button
                if (!busy) {
                    onClick {
                        onClick()
                        true
                    }
                }
            },
    )
}

private data class FollowLook(
    val text: StringResource,
    val glyph: String,
    val variant: ButtonVariant,
    val description: StringResource,
)

private fun LazyListScope.statsItems(state: UserProfileState, onAction: (UserProfileAction) -> Unit) {
    val stats = state.stats
    when {
        stats != null -> {
            item(key = "streak") { StreakBlock(stats, seed = state.streakSeed) }
            item(key = "stats") { PublicStatCards(stats) }
        }
        state.statsFailed -> item(key = "stats-failed") {
            StatsFailed(onRetry = { onAction(UserProfileAction.RetryStats) })
        }
        else -> item(key = "stats-loading") { StatsSkeleton() }
    }
}

private fun LazyListScope.fartsItems(state: UserProfileState, onAction: (UserProfileAction) -> Unit) {
    val farts = state.farts
    when {
        state.nothingPublic -> item(
            key = "nothing-public"
        ) { QuietLine(stringResource(Res.string.user_nothing_public)) }
        farts.loading -> items(
            SKELETON_ROWS
        ) { Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.huge + Spacing.sm)) }
        farts.firstFailed -> item(key = "farts-failed") {
            HistoryRetry(
                message = stringResource(Res.string.user_farts_failed),
                onRetry = { onAction(UserProfileAction.RetryFarts) },
            )
        }
        farts.rows.isEmpty() -> item(key = "farts-empty") {
            // A teen asking a teen: their farts are friends-only until the request is approved.
            val asking = state.button == FollowButton.REQUEST || state.button == FollowButton.REQUESTED
            QuietLine(
                stringResource(if (asking) Res.string.user_farts_friends_only else line(emptyLines, state.streakSeed)),
            )
        }
        else -> {
            items(farts.rows, key = { it.id }) { fart ->
                HistoryRow(
                    fart = fart,
                    nowEpochMs = farts.nowEpochMs,
                    onClick = { onAction(UserProfileAction.FartTapped(fart.id)) },
                    theirs = true,
                )
            }
            when {
                farts.pageFailed -> item(key = "page-failed") {
                    HistoryRetry(
                        message = stringResource(Res.string.profile_history_page_failed),
                        onRetry = { onAction(UserProfileAction.RetryPage) },
                    )
                }
                farts.pageLoading -> item(key = "page-loading") {
                    LoadingState(Modifier.fillMaxWidth().padding(vertical = Spacing.md))
                }
            }
        }
    }
}

@Composable
private fun QuietLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.xl),
    )
}

/** Placeholder blocks for identity, counts, streak, stats and rows (decision 13). */
@Composable
private fun LoadingContent() {
    val loading = stringResource(Res.string.user_loading)
    Column(
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = loading },
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.huge))
        Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget))
        StatsSkeleton()
        repeat(SKELETON_ROWS) { Skeleton(Modifier.fillMaxWidth().heightIn(min = Spacing.huge + Spacing.sm)) }
    }
}

@Composable
private fun FailedContent(seed: Int, onAction: (UserProfileAction) -> Unit) {
    EmptyState(
        title = stringResource(Res.string.user_failed_title),
        body = stringResource(line(failedLines, seed)),
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.huge),
        action = {
            FartButton(text = stringResource(Res.string.state_retry), onClick = { onAction(UserProfileAction.Retry) })
        },
    )
}

@Composable
private fun GoneContent(onAction: (UserProfileAction) -> Unit) {
    EmptyState(
        title = stringResource(Res.string.user_gone_title),
        body = stringResource(Res.string.user_gone_body),
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.huge),
        action = {
            FartButton(
                text = stringResource(Res.string.user_back),
                onClick = { onAction(UserProfileAction.Back) },
                variant = ButtonVariant.Secondary,
            )
        },
    )
}

/** Avatar, name, "You blocked them" and Unblock (decision 9); nothing else of theirs. */
@Composable
private fun BlockedContent(header: ProfileHeaderState, onAction: (UserProfileAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.huge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = avatarArt(header.avatarId),
            size = AvatarScale.Large,
            modifier = Modifier.clearAndSetSemantics {}
        )
        header.displayName?.let { Text(text = it, style = MaterialTheme.typography.titleLarge) }
        Text(
            text = stringResource(Res.string.user_blocked_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FartButton(
            text = stringResource(Res.string.blocked_unblock),
            onClick = { onAction(UserProfileAction.OpenUnblock) },
            variant = ButtonVariant.Secondary,
        )
    }
}

// ---- Sheets and dialogs ----

/** The confirm sheet, the report sheet, the block dialog and "Get this look": at most one at a time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UserProfileOverlays(state: UserProfileState, onAction: (UserProfileAction) -> Unit) {
    val name = state.header.displayName.orEmpty()
    state.confirm?.let { confirm ->
        FartBottomSheet(onDismiss = { onAction(UserProfileAction.DismissConfirm) }) {
            ConfirmContent(confirm, name, onAction)
        }
    }
    val forward: (FartSafetyAction) -> Unit = { action -> action.toUserAction()?.let(onAction) }
    when (state.safety) {
        UserSafetyStep.REPORT_PICK, UserSafetyStep.REPORT_SENT -> ReportReasonSheet(
            state = FartSafetyState(
                step = if (state.safety == UserSafetyStep.REPORT_PICK) SafetyStep.REPORT_PICK else SafetyStep.REPORT_SENT,
                reason = state.reportReason,
                canBlock = state.canBlockAfterReport,
            ),
            onAction = forward,
            title = stringResource(
                Res.string.user_report_title,
                name.ifEmpty { stringResource(Res.string.blocked_unknown_name) },
            ),
            body = stringResource(Res.string.user_report_body),
        )
        UserSafetyStep.BLOCK_CONFIRM -> BlockUserDialog(
            onAction = forward,
            title = stringResource(Res.string.user_block_title, name),
            body = stringResource(Res.string.user_block_body),
        )
        UserSafetyStep.UNBLOCK_CONFIRM -> UnblockUserDialog(
            name = state.header.displayName,
            onConfirm = { onAction(UserProfileAction.ConfirmUnblock) },
            onDismiss = { onAction(UserProfileAction.DismissSafety) },
        )
        UserSafetyStep.NONE -> Unit
    }
    state.look?.let { look ->
        FartBottomSheet(onDismiss = { onAction(UserProfileAction.DismissLook) }) { LookContent(look, name, onAction) }
    }
}

/** The shared report sheet and block dialog speak the fart flow's actions; these are their profile equivalents. */
private fun FartSafetyAction.toUserAction(): UserProfileAction? = when (this) {
    is FartSafetyAction.PickReason -> UserProfileAction.PickReason(reason)
    FartSafetyAction.SubmitReport -> UserProfileAction.SubmitReport
    FartSafetyAction.BlockAfterReport -> UserProfileAction.BlockAfterReport
    FartSafetyAction.ConfirmBlock -> UserProfileAction.ConfirmBlock
    FartSafetyAction.Dismiss -> UserProfileAction.DismissSafety
    is FartSafetyAction.OpenReport, is FartSafetyAction.OpenBlock -> null
}

/** "Unfollow X?" or "Cancel request?" (decision 3): silent to the other person. */
@Composable
private fun ConfirmContent(confirm: FollowConfirm, name: String, onAction: (UserProfileAction) -> Unit) {
    val unfollow = confirm == FollowConfirm.UNFOLLOW
    SheetColumn {
        Text(
            text = if (unfollow) {
                stringResource(Res.string.user_unfollow_title, name)
            } else {
                stringResource(Res.string.user_cancel_request_title)
            },
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(if (unfollow) Res.string.user_unfollow_body else Res.string.user_cancel_request_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FartButton(
            text = stringResource(
                if (unfollow) Res.string.user_unfollow_confirm else Res.string.user_cancel_request_confirm
            ),
            onClick = { onAction(UserProfileAction.ConfirmFollowChange) },
            variant = ButtonVariant.Destructive,
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
        )
        FartButton(
            text = stringResource(
                if (unfollow) Res.string.user_unfollow_cancel else Res.string.user_cancel_request_keep
            ),
            onClick = { onAction(UserProfileAction.DismissConfirm) },
            variant = ButtonVariant.Text,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * "Get this look" (decision 11): the avatar, its name, how the viewer gets it, and one button: Wear it (owned or free)
 * or See in Store (premium, not owned). No ad option, no countdown, no scarcity.
 */
@Composable
private fun LookContent(look: LookSheet, name: String, onAction: (UserProfileAction) -> Unit) {
    SheetColumn(centered = true) {
        Avatar(
            content = avatarArt(look.avatarId),
            size = AvatarScale.Large,
            modifier = Modifier.clearAndSetSemantics {}
        )
        look.name?.let { Text(text = it, style = MaterialTheme.typography.titleLarge) }
        val (tag, tagColor) = when (look.status) {
            CosmeticStatus.LOCKED -> Res.string.user_look_premium to FartMap.semantic.warning
            CosmeticStatus.FREE -> Res.string.user_look_free to MaterialTheme.colorScheme.onSurfaceVariant
            CosmeticStatus.OWNED -> Res.string.user_look_owned to MaterialTheme.colorScheme.primary
        }
        Text(text = stringResource(tag).displayCaps(), style = MaterialTheme.typography.labelLarge, color = tagColor)
        Text(
            text = when {
                look.wearing -> stringResource(Res.string.user_look_wearing_body)
                look.status == CosmeticStatus.LOCKED -> stringResource(Res.string.user_look_premium_body, name)
                look.status == CosmeticStatus.OWNED -> stringResource(Res.string.user_look_owned_body)
                else -> stringResource(Res.string.user_look_free_body)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        when {
            look.wearing -> Unit
            look.status == CosmeticStatus.LOCKED -> FartButton(
                text = stringResource(Res.string.user_look_store),
                onClick = { onAction(UserProfileAction.LookInStore) },
                leading = STORE_GLYPH,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            )
            else -> FartButton(
                text = stringResource(Res.string.user_look_wear),
                onClick = { onAction(UserProfileAction.WearLook) },
                leading = WEAR_GLYPH,
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
            )
        }
        FartButton(
            text = stringResource(Res.string.user_look_close),
            onClick = { onAction(UserProfileAction.DismissLook) },
            variant = ButtonVariant.Text,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun SheetColumn(centered: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.xl),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        content = content,
    )
}

// ---- Previews ----

private val previewHeader = ProfileHeaderState(
    loaded = true,
    displayName = "Zesty Tuba 12",
    avatarId = "avatar_gas_monarch",
)

private val previewStats = ProfileStats(
    streak = 5,
    best = 9,
    hint = StreakHint.NONE,
    farts = 128,
    reactions = 0,
    countryCount = 4,
    countries = emptyList(),
)

@Suppress("MagicNumber") // preview sample data
private val previewRows = listOf(
    MapFart(
        id = "f1", authorUid = "u2", lat = 0.0, lng = 0.0, flavorLevel = 3, timestampEpochMs = 0,
        visibility = VisibilityMode.PUBLIC, description = "Elevator, floor 9. Zero regrets.", intensity = 0.72,
        reactionCount = 12, avatarId = "avatar_gas_monarch",
    ),
    MapFart(
        id = "f2", authorUid = "u2", lat = 0.0, lng = 0.0, flavorLevel = 4, timestampEpochMs = 0,
        visibility = VisibilityMode.FOLLOWERS, description = "Family dinner. Grandma knows.", intensity = 0.9,
        reactionCount = 4, avatarId = "avatar_gas_monarch",
    ),
)

private val readyState = UserProfileState(
    page = UserProfilePage.READY,
    header = previewHeader,
    counts = FollowCounts(followers = 42, following = 17),
    button = FollowButton.FOLLOW,
    stats = previewStats,
    farts = HistoryState(rows = previewRows.take(1), loading = false, endReached = true, nowEpochMs = 7_200_000),
)

@Preview
@Composable
private fun UserProfileLoadingPreview() = FartMapTheme { UserProfileScreen(UserProfileState(), {}) }

@Preview
@Composable
private fun UserProfileCanFollowPreview() = FartMapTheme { UserProfileScreen(readyState, {}) }

@Preview
@Composable
private fun UserProfileSupporterPreview() = FartMapTheme {
    val header = previewHeader.copy(displayName = "Sir Reginald Bottomburp the Third", isSupporter = true)
    UserProfileScreen(readyState.copy(header = header), {})
}

@Preview
@Composable
private fun UserProfileFollowingPreview() = FartMapTheme {
    UserProfileScreen(
        readyState.copy(button = FollowButton.FOLLOWING, farts = readyState.farts.copy(rows = previewRows)),
        {},
    )
}

@Preview
@Composable
private fun UserProfileNoButtonPreview() = FartMapTheme {
    UserProfileScreen(readyState.copy(button = FollowButton.HIDDEN, nothingPublic = true), {})
}

@Preview
@Composable
private fun UserProfileNoFartsPreview() = FartMapTheme {
    UserProfileScreen(
        readyState.copy(
            stats = previewStats.copy(streak = 0, best = 0, hint = StreakHint.OTHER_NEW, farts = 0, countryCount = 0),
            farts = HistoryState(loading = false, endReached = true),
            offline = true,
        ),
        {},
    )
}

@Preview
@Composable
private fun UserProfileBlockedPreview() = FartMapTheme {
    UserProfileScreen(UserProfileState(page = UserProfilePage.BLOCKED, header = previewHeader), {})
}

@Preview
@Composable
private fun UserProfileGonePreview() = FartMapTheme {
    UserProfileScreen(UserProfileState(page = UserProfilePage.NOT_AVAILABLE), {})
}

@Preview
@Composable
private fun UserProfileFailedPreview() = FartMapTheme {
    UserProfileScreen(UserProfileState(page = UserProfilePage.FAILED), {})
}

@Preview
@Composable
private fun UserProfileConfirmPreview() = FartMapTheme {
    ConfirmContent(FollowConfirm.UNFOLLOW, "Zesty Tuba 12", onAction = {})
}

@Preview
@Composable
private fun UserProfileLookPreview() = FartMapTheme {
    LookContent(
        LookSheet("avatar_gas_monarch", "The Gas Monarch", CosmeticStatus.LOCKED),
        "Zesty Tuba 12",
        onAction = {},
    )
}
