package com.ahmetbozkan.fartmap.feature.settings.presentation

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.blocked_back
import com.ahmetbozkan.fartmap.resources.blocked_dialog_body
import com.ahmetbozkan.fartmap.resources.blocked_dialog_cancel
import com.ahmetbozkan.fartmap.resources.blocked_dialog_confirm
import com.ahmetbozkan.fartmap.resources.blocked_dialog_title
import com.ahmetbozkan.fartmap.resources.blocked_empty
import com.ahmetbozkan.fartmap.resources.blocked_error
import com.ahmetbozkan.fartmap.resources.blocked_retry
import com.ahmetbozkan.fartmap.resources.blocked_title
import com.ahmetbozkan.fartmap.resources.blocked_unblock
import com.ahmetbozkan.fartmap.resources.blocked_unblock_cd
import com.ahmetbozkan.fartmap.resources.blocked_unblocked
import com.ahmetbozkan.fartmap.resources.blocked_unknown_name
import com.ahmetbozkan.fartmap.resources.ic_arrow_back
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Settings → Blocked people (STORY-01-07-02), pushed from Settings without the tab bar. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun BlockedPeopleHost(
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BlockedPeopleViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                BlockedPeopleEvent.Close -> currentOnClose()
                BlockedPeopleEvent.Unblocked -> snackbar.showSnackbar(getString(Res.string.blocked_unblocked))
                is BlockedPeopleEvent.ShowMessage -> snackbar.showSnackbar(getString(event.error.messageResource()))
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
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(onBack = { onAction(BlockedPeopleAction.Back) })
                when (state.phase) {
                    BlockedPeoplePhase.LOADING -> Centered { CircularProgressIndicator() }
                    BlockedPeoplePhase.EMPTY -> Centered { Message(stringResource(Res.string.blocked_empty)) }
                    BlockedPeoplePhase.ERROR -> Centered {
                        Message(stringResource(Res.string.blocked_error))
                        OutlinedButton(
                            onClick = { onAction(BlockedPeopleAction.Retry) },
                            shape = PillShape,
                            modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
                        ) {
                            Text(stringResource(Res.string.blocked_retry))
                        }
                    }
                    BlockedPeoplePhase.LOADED -> PeopleList(
                        people = state.people,
                        onUnblock = { onAction(BlockedPeopleAction.UnblockTapped(it)) },
                    )
                }
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    state.unblockPrompt?.let { person ->
        UnblockDialog(
            name = person.nameOrFallback(),
            onConfirm = { onAction(BlockedPeopleAction.ConfirmUnblock) },
            onCancel = { onAction(BlockedPeopleAction.CancelUnblock) },
        )
    }
}

@Composable
private fun BlockedPerson.nameOrFallback(): String = displayName ?: stringResource(Res.string.blocked_unknown_name)

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.topBarHeight).padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Spacing.minTouchTarget)) {
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_back),
                contentDescription = stringResource(Res.string.blocked_back),
            )
        }
        Text(text = stringResource(Res.string.blocked_title), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(Spacing.screenEdge),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        content()
    }
}

@Composable
private fun Message(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
}

@Composable
private fun PeopleList(people: List<BlockedPerson>, onUnblock: (BlockedPerson) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(Spacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
    ) {
        items(people, key = { it.uid }) { person -> PersonRow(person = person, onUnblock = { onUnblock(person) }) }
    }
}

@Composable
private fun PersonRow(person: BlockedPerson, onUnblock: () -> Unit) {
    val name = person.nameOrFallback()
    val unblockDescription = stringResource(Res.string.blocked_unblock_cd, name)
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = Spacing.cardPadding, end = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(
                onClick = onUnblock,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget)
                    .semantics { contentDescription = unblockDescription },
            ) {
                Text(stringResource(Res.string.blocked_unblock))
            }
        }
    }
}

/** Two equal text buttons: informing, not pushing. */
@Composable
private fun UnblockDialog(name: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.blocked_dialog_title, name)) },
        text = { Text(stringResource(Res.string.blocked_dialog_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.blocked_dialog_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.blocked_dialog_cancel)) }
        },
    )
}

private val previewPeople = listOf(
    BlockedPerson(uid = "b", displayName = "Breezy Bean 40"),
    BlockedPerson(uid = "z", displayName = "Zesty Tuba 12"),
    BlockedPerson(uid = "x", displayName = null),
)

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
private fun BlockedPeopleLoadedPreview() = FartMapTheme(darkTheme = true) {
    BlockedPeopleScreen(BlockedPeopleState(phase = BlockedPeoplePhase.LOADED, people = previewPeople), {})
}

@Preview
@Composable
private fun BlockedPeopleErrorPreview() = FartMapTheme {
    BlockedPeopleScreen(BlockedPeopleState(phase = BlockedPeoplePhase.ERROR), {})
}

@Preview
@Composable
private fun BlockedPeopleDialogPreview() = FartMapTheme {
    BlockedPeopleScreen(
        BlockedPeopleState(phase = BlockedPeoplePhase.LOADED, people = previewPeople, unblockPrompt = previewPeople[1]),
        {},
    )
}
