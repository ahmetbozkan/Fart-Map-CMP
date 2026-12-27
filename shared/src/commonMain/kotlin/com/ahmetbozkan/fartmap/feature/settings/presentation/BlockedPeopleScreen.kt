package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.presentation.fart.UnblockUserDialog
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.blocked_empty_body
import com.ahmetbozkan.fartmap.resources.blocked_empty_title
import com.ahmetbozkan.fartmap.resources.blocked_error_body
import com.ahmetbozkan.fartmap.resources.blocked_error_title
import com.ahmetbozkan.fartmap.resources.blocked_offline_body
import com.ahmetbozkan.fartmap.resources.blocked_offline_title
import com.ahmetbozkan.fartmap.resources.blocked_retry
import com.ahmetbozkan.fartmap.resources.blocked_title
import com.ahmetbozkan.fartmap.resources.blocked_unblock
import com.ahmetbozkan.fartmap.resources.blocked_unblock_cd
import com.ahmetbozkan.fartmap.resources.blocked_unblocked
import com.ahmetbozkan.fartmap.resources.blocked_unknown_name
import com.ahmetbozkan.fartmap.resources.lists_open_person
import com.ahmetbozkan.fartmap.resources.profile_offline
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val UNKNOWN_GLYPH = "👤"
private const val LOADING_ROWS = 4

/** Settings → Blocked people (`19-settings-safety/screens/blocked-people.md`), pushed without the tab bar. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BlockedPeopleHost(
    onClose: () -> Unit,
    onOpenProfile: (uid: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BlockedPeopleViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenProfile by rememberUpdatedState(onOpenProfile)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                BlockedPeopleEvent.Close -> currentOnClose()
                is BlockedPeopleEvent.OpenProfile -> currentOnOpenProfile(event.uid)
                // Launched, so a showing snackbar never holds back the collector.
                BlockedPeopleEvent.Unblocked ->
                    launch { snackbar.showSnackbar(getString(Res.string.blocked_unblocked)) }
                is BlockedPeopleEvent.ShowMessage ->
                    launch { snackbar.showSnackbar(getString(event.error.messageResource())) }
            }
        }
    }
    BackHandler { viewModel.onAction(BlockedPeopleAction.Back) }
    BlockedPeopleScreen(
        state = state,
        onAction = viewModel::onAction,
        snackbarHostState = snackbar,
        modifier = modifier,
    )
}

@Composable
fun BlockedPeopleScreen(
    state: BlockedPeopleState,
    onAction: (BlockedPeopleAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                FartTopBar(
                    title = stringResource(Res.string.blocked_title),
                    onBack = { onAction(BlockedPeopleAction.Back) },
                    modifier = Modifier.padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
                )
                when (state.phase) {
                    BlockedPeoplePhase.LOADING -> LoadingRows()
                    BlockedPeoplePhase.EMPTY -> EmptyState(
                        title = stringResource(Res.string.blocked_empty_title),
                        body = stringResource(Res.string.blocked_empty_body),
                    )
                    BlockedPeoplePhase.UNKNOWN -> EmptyState(
                        title = stringResource(Res.string.blocked_offline_title),
                        body = stringResource(Res.string.blocked_offline_body),
                    )
                    BlockedPeoplePhase.ERROR -> EmptyState(
                        title = stringResource(Res.string.blocked_error_title),
                        body = stringResource(Res.string.blocked_error_body),
                    ) {
                        FartButton(
                            text = stringResource(Res.string.blocked_retry),
                            onClick = { onAction(BlockedPeopleAction.Retry) },
                        )
                    }
                    BlockedPeoplePhase.LOADED -> PeopleList(state, onAction)
                }
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    state.unblockPrompt?.let { person ->
        UnblockUserDialog(
            name = person.displayName,
            onConfirm = { onAction(BlockedPeopleAction.ConfirmUnblock) },
            onDismiss = { onAction(BlockedPeopleAction.CancelUnblock) },
        )
    }
}

@Composable
private fun LoadingRows() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        repeat(LOADING_ROWS) { Skeleton(Modifier.fillMaxWidth().height(Spacing.minTouchTarget + Spacing.sm)) }
    }
}

@Composable
private fun PeopleList(state: BlockedPeopleState, onAction: (BlockedPeopleAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = Spacing.screenEdge, vertical = Spacing.sm),
    ) {
        if (state.offline) {
            item(key = "offline") { OfflineBanner(text = stringResource(Res.string.profile_offline)) }
        }
        items(state.people, key = { it.uid }) { person ->
            PersonRow(person, onAction)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** Avatar + name; the row opens their blocked profile. Without a readable profile only Unblock works (decision 4). */
@Composable
private fun PersonRow(person: BlockedPerson, onAction: (BlockedPeopleAction) -> Unit) {
    val known = person.displayName != null
    val name = person.displayName ?: stringResource(Res.string.blocked_unknown_name)
    val openLabel = stringResource(Res.string.lists_open_person)
    val unblockLabel = stringResource(Res.string.blocked_unblock_cd, name)
    val open = if (known) {
        Modifier.clickable(role = Role.Button, onClickLabel = openLabel) {
            onAction(BlockedPeopleAction.OpenPerson(person))
        }
    } else {
        Modifier
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget + Spacing.sm)
            .then(open)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = if (known) avatarArt(person.avatarId) else AvatarArt.Glyph(UNKNOWN_GLYPH),
            size = AvatarScale.Small,
            modifier = Modifier.clearAndSetSemantics {},
        )
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            color = if (known) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        FartButton(
            text = stringResource(Res.string.blocked_unblock),
            onClick = { onAction(BlockedPeopleAction.UnblockTapped(person)) },
            variant = ButtonVariant.Secondary,
            modifier = Modifier.semantics { contentDescription = unblockLabel },
        )
    }
}

private val previewPeople = listOf(
    BlockedPerson(uid = "b", displayName = "Breezy Bean 40", avatarId = "avatar_free_bean"),
    BlockedPerson(uid = "x", displayName = null),
    BlockedPerson(uid = "z", displayName = "Zesty Tuba 12"),
)

private val previewLoaded = BlockedPeopleState(phase = BlockedPeoplePhase.LOADED, people = previewPeople)

@Preview
@Composable
private fun BlockedPeopleLoadingPreview() = FartMapTheme { BlockedPeopleScreen(BlockedPeopleState(), {}) }

@Preview
@Composable
private fun BlockedPeopleEmptyPreview() = FartMapTheme {
    BlockedPeopleScreen(BlockedPeopleState(phase = BlockedPeoplePhase.EMPTY), {})
}

@Preview
@Composable
private fun BlockedPeopleLoadedPreview() = FartMapTheme { BlockedPeopleScreen(previewLoaded.copy(offline = true), {}) }

@Preview
@Composable
private fun BlockedPeopleUnknownPreview() = FartMapTheme {
    BlockedPeopleScreen(BlockedPeopleState(phase = BlockedPeoplePhase.UNKNOWN), {})
}

@Preview
@Composable
private fun BlockedPeopleErrorPreview() = FartMapTheme {
    BlockedPeopleScreen(BlockedPeopleState(phase = BlockedPeoplePhase.ERROR), {})
}

@Preview
@Composable
private fun BlockedPeopleDialogPreview() = FartMapTheme {
    BlockedPeopleScreen(previewLoaded.copy(unblockPrompt = previewPeople[2]), {})
}
