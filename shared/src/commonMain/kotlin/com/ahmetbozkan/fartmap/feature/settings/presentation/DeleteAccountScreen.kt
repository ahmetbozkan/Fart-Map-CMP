package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.delete_all_access_body
import com.ahmetbozkan.fartmap.resources.delete_all_access_button
import com.ahmetbozkan.fartmap.resources.delete_all_access_title
import com.ahmetbozkan.fartmap.resources.delete_finish
import com.ahmetbozkan.fartmap.resources.delete_gone_farts
import com.ahmetbozkan.fartmap.resources.delete_gone_profile
import com.ahmetbozkan.fartmap.resources.delete_gone_social
import com.ahmetbozkan.fartmap.resources.delete_gone_title
import com.ahmetbozkan.fartmap.resources.delete_gone_unlocks
import com.ahmetbozkan.fartmap.resources.delete_offline
import com.ahmetbozkan.fartmap.resources.delete_stays_purchases
import com.ahmetbozkan.fartmap.resources.delete_stays_reports
import com.ahmetbozkan.fartmap.resources.delete_stays_title
import com.ahmetbozkan.fartmap.resources.delete_subscription_line
import com.ahmetbozkan.fartmap.resources.delete_unfinished_body
import com.ahmetbozkan.fartmap.resources.delete_unfinished_title
import com.ahmetbozkan.fartmap.resources.paywall_page_failed
import com.ahmetbozkan.fartmap.resources.settings_delete_account
import com.ahmetbozkan.fartmap.resources.settings_delete_body
import com.ahmetbozkan.fartmap.resources.settings_delete_cancel
import com.ahmetbozkan.fartmap.resources.settings_delete_confirm
import com.ahmetbozkan.fartmap.resources.settings_delete_title
import com.ahmetbozkan.fartmap.resources.settings_deleting_account
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val DIMMED_ALPHA = 0.38f

/**
 * Settings → Delete account (`19-settings-safety/screens/delete-account.md`), pushed without the tab bar. Without
 * [onClose] it is the root itself (a half-deleted account), and there is nowhere to go back to.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DeleteAccountHost(
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier,
    viewModel: DeleteAccountViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val pages = LocalUriHandler.current
    val currentOnClose by rememberUpdatedState(onClose)
    LaunchedEffect(viewModel, pages) {
        viewModel.events.collect { event ->
            when (event) {
                DeleteAccountEvent.Close -> currentOnClose?.invoke()
                is DeleteAccountEvent.OpenUrl -> try {
                    pages.openUri(event.url)
                } catch (_: IllegalArgumentException) {
                    // No app can open web pages. The ViewModel logs it and says so.
                    viewModel.onAction(DeleteAccountAction.PageNotOpened)
                }
                // Launched, so a showing message never holds back the next event.
                DeleteAccountEvent.ShowPageFailed ->
                    launch { snackbar.showSnackbar(getString(Res.string.paywall_page_failed)) }
            }
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(DeleteAccountAction.Resumed)
        onPauseOrDispose { }
    }
    // While deleting, the ViewModel ignores it, so nobody leaves halfway.
    BackHandler(enabled = onClose != null || state.isDeleting) { viewModel.onAction(DeleteAccountAction.Back) }
    DeleteAccountScreen(
        state = state,
        onAction = viewModel::onAction,
        snackbarHostState = snackbar,
        canGoBack = onClose != null,
        modifier = modifier,
    )
}

@Composable
fun DeleteAccountScreen(
    state: DeleteAccountState,
    onAction: (DeleteAccountAction) -> Unit,
    modifier: Modifier = Modifier,
    canGoBack: Boolean = true,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                FartTopBar(
                    title = stringResource(Res.string.settings_delete_account),
                    onBack = { onAction(DeleteAccountAction.Back) }.takeIf { canGoBack },
                    modifier = Modifier
                        .padding(horizontal = Spacing.screenEdge)
                        .alpha(if (state.isDeleting) DIMMED_ALPHA else 1f),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = Spacing.screenEdge, end = Spacing.screenEdge, bottom = Spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    if (state.isOffline) OfflineBanner(text = stringResource(Res.string.delete_offline))
                    if (state.isUnfinished) UnfinishedNote()
                    WhatHappens(state, onAction)
                    DeleteButton(state, onAction)
                }
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    if (state.isAsking) {
        FartDialog(
            title = stringResource(Res.string.settings_delete_title),
            body = stringResource(Res.string.settings_delete_body),
            confirmText = stringResource(Res.string.settings_delete_confirm),
            onConfirm = { onAction(DeleteAccountAction.Confirm) },
            dismissText = stringResource(Res.string.settings_delete_cancel),
            onDismiss = { onAction(DeleteAccountAction.Cancel) },
            destructive = true,
        )
    }
}

@Composable
private fun WhatHappens(state: DeleteAccountState, onAction: (DeleteAccountAction) -> Unit) {
    Column(
        modifier = Modifier.alpha(if (state.isDeleting) DIMMED_ALPHA else 1f),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (state.hasAllAccess) AllAccessNote(onAction)
        Facts(
            title = Res.string.delete_gone_title,
            facts = listOf(
                "💨" to Res.string.delete_gone_farts,
                "😂" to Res.string.delete_gone_social,
                "👤" to Res.string.delete_gone_profile,
                "👑" to Res.string.delete_gone_unlocks,
            ),
        )
        Facts(
            title = Res.string.delete_stays_title,
            facts = listOf("🚩" to Res.string.delete_stays_reports, "🧾" to Res.string.delete_stays_purchases),
        )
        if (!state.hasAllAccess) {
            Text(
                text = stringResource(Res.string.delete_subscription_line),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

@Composable
private fun Facts(title: StringResource, facts: List<Pair<String, StringResource>>) {
    GroupTitle(title)
    SettingsPanel {
        Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)) {
            facts.forEach { (glyph, text) ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Text(
                        text = glyph,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun AllAccessNote(onAction: (DeleteAccountAction) -> Unit) = NoteCard(
    title = Res.string.delete_all_access_title,
    body = Res.string.delete_all_access_body,
    border = MaterialTheme.colorScheme.outline,
) {
    FartButton(
        text = stringResource(Res.string.delete_all_access_button),
        onClick = { onAction(DeleteAccountAction.OpenSubscriptions) },
        variant = ButtonVariant.Tonal,
        size = ButtonSize.Small,
    )
}

/** Announced: it appears while the reader waits for the deletion to finish. */
@Composable
private fun UnfinishedNote() = NoteCard(
    title = Res.string.delete_unfinished_title,
    body = Res.string.delete_unfinished_body,
    border = MaterialTheme.colorScheme.error,
    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
)

@Composable
private fun NoteCard(
    title: StringResource,
    body: StringResource,
    border: Color,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit = {},
) = Column(
    modifier = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
        .border(1.dp, border, MaterialTheme.shapes.medium)
        .padding(Spacing.md),
    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
) {
    Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
    action()
}

@Composable
private fun DeleteButton(state: DeleteAccountState, onAction: (DeleteAccountAction) -> Unit) = FartButton(
    text = stringResource(
        when {
            state.isDeleting -> Res.string.settings_deleting_account
            state.isUnfinished -> Res.string.delete_finish
            else -> Res.string.settings_delete_account
        },
    ),
    onClick = { onAction(DeleteAccountAction.DeleteTapped) },
    variant = ButtonVariant.Destructive,
    enabled = !state.isOffline || state.isDeleting,
    loading = state.isDeleting,
    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
)

@Composable
private fun Page(state: DeleteAccountState) = FartMapTheme { DeleteAccountScreen(state, {}) }

@Preview
@Composable
private fun DeleteAccountPreview() = Page(DeleteAccountState())

@Preview
@Composable
private fun DeleteAccountSubscriberPreview() = Page(DeleteAccountState(hasAllAccess = true))

@Preview
@Composable
private fun DeleteAccountAskingPreview() = Page(DeleteAccountState(isAsking = true))

@Preview
@Composable
private fun DeleteAccountDeletingPreview() = Page(DeleteAccountState(isDeleting = true))

@Preview
@Composable
private fun DeleteAccountOfflinePreview() = Page(DeleteAccountState(isOffline = true))

@Preview
@Composable
private fun DeleteAccountUnfinishedPreview() = Page(DeleteAccountState(isUnfinished = true))
