package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.presentation.paywall.AllAccessPaywall
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_gallery_entry
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.paywall_page_failed
import com.ahmetbozkan.fartmap.resources.paywall_restored
import com.ahmetbozkan.fartmap.resources.settings_address_copied
import com.ahmetbozkan.fartmap.resources.settings_link_conflict
import com.ahmetbozkan.fartmap.resources.settings_restore_nothing
import com.ahmetbozkan.fartmap.resources.settings_restore_offline
import com.ahmetbozkan.fartmap.resources.settings_title
import com.ahmetbozkan.fartmap.resources.settings_version
import com.ahmetbozkan.fartmap.resources.unlock_restore_failed
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Settings (`19-settings-safety/screens/settings.md`), pushed from Profile or the map without the tab bar. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsHost(
    onClose: () -> Unit,
    onOpenFollowing: () -> Unit,
    onOpenBlockedPeople: () -> Unit,
    onOpenDeleteAccount: () -> Unit,
    onOpenComponentGallery: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val pages = LocalUriHandler.current
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenFollowing by rememberUpdatedState(onOpenFollowing)
    val currentOnOpenBlockedPeople by rememberUpdatedState(onOpenBlockedPeople)
    val currentOnOpenDeleteAccount by rememberUpdatedState(onOpenDeleteAccount)
    val currentOnOpenComponentGallery by rememberUpdatedState(onOpenComponentGallery)
    LaunchedEffect(viewModel, pages) {
        // Launched, so a showing message never holds back the next event.
        fun show(message: StringResource, duration: SnackbarDuration = SnackbarDuration.Short) = launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(getString(message), duration = duration)
        }
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Close -> currentOnClose()
                SettingsEvent.OpenFollowing -> currentOnOpenFollowing()
                SettingsEvent.OpenBlockedPeople -> currentOnOpenBlockedPeople()
                SettingsEvent.OpenDeleteAccount -> currentOnOpenDeleteAccount()
                SettingsEvent.OpenComponentGallery -> currentOnOpenComponentGallery()
                is SettingsEvent.OpenUrl -> try {
                    pages.openUri(event.url)
                } catch (_: IllegalArgumentException) {
                    // No app can open web pages. The ViewModel logs it and says so.
                    viewModel.onAction(SettingsAction.PageNotOpened)
                }
                is SettingsEvent.ShowNote -> show(event.note.messageResource(), event.note.duration())
                is SettingsEvent.ShowMessage -> show(event.error.messageResource())
            }
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(SettingsAction.Resumed)
        onPauseOrDispose { }
    }
    BackHandler { viewModel.onAction(SettingsAction.Back) }
    SettingsScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
    if (state.isAllAccessOpen) {
        AllAccessPaywall(
            source = AnalyticsEvent.PaywallSource.SETTINGS,
            returnTo = UnlockHost.SETTINGS,
            onClose = { viewModel.onAction(SettingsAction.CloseAllAccess) },
        )
    }
}

private fun SettingsNote.messageResource(): StringResource = when (this) {
    SettingsNote.LINKED -> Res.string.link_card_success
    SettingsNote.LINK_CONFLICT -> Res.string.settings_link_conflict
    SettingsNote.RESTORED -> Res.string.paywall_restored
    SettingsNote.NOTHING_TO_RESTORE -> Res.string.settings_restore_nothing
    SettingsNote.RESTORE_OFFLINE -> Res.string.settings_restore_offline
    SettingsNote.RESTORE_FAILED -> Res.string.unlock_restore_failed
    SettingsNote.ADDRESS_COPIED -> Res.string.settings_address_copied
    SettingsNote.PAGE_FAILED -> Res.string.paywall_page_failed
}

/** The two that explain what to do next need more time to read. */
private fun SettingsNote.duration(): SnackbarDuration = when (this) {
    SettingsNote.LINK_CONFLICT, SettingsNote.RESTORE_FAILED -> SnackbarDuration.Long
    else -> SnackbarDuration.Short
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                FartTopBar(
                    title = stringResource(Res.string.settings_title),
                    onBack = { onAction(SettingsAction.Back) },
                    modifier = Modifier.padding(horizontal = Spacing.screenEdge),
                )
                SettingsList(state = state, onAction = onAction)
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    SettingsDialogs(state, onAction)
}

@Composable
private fun SettingsList(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.screenEdge, end = Spacing.screenEdge, bottom = Spacing.xl),
    ) {
        AccountGroup(state, onAction)
        PurchasesGroup(state, onAction)
        NotificationsGroup(state, onAction)
        MapGroup(state, onAction)
        PrivacyGroup(state, onAction)
        HelpGroup(state, onAction)
        LeavingGroup(state, onAction)
        Text(
            text = stringResource(Res.string.settings_version, state.appVersion),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = Spacing.lg),
        )
        if (state.showComponentGallery) {
            SettingsPanel(Modifier.padding(top = Spacing.lg)) {
                LinkRow(
                    title = stringResource(Res.string.component_gallery_entry),
                    enabled = !state.signingOut,
                    onClick = { onAction(SettingsAction.OpenComponentGallery) },
                )
            }
        }
    }
}
