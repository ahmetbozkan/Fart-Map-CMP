package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_gallery_entry
import com.ahmetbozkan.fartmap.resources.ic_arrow_back
import com.ahmetbozkan.fartmap.resources.log_sound_play_on_tap
import com.ahmetbozkan.fartmap.resources.profile_telemetry_body
import com.ahmetbozkan.fartmap.resources.profile_telemetry_title
import com.ahmetbozkan.fartmap.resources.settings_back
import com.ahmetbozkan.fartmap.resources.settings_blocked_body
import com.ahmetbozkan.fartmap.resources.settings_blocked_button
import com.ahmetbozkan.fartmap.resources.settings_blocked_title
import com.ahmetbozkan.fartmap.resources.settings_delete_account
import com.ahmetbozkan.fartmap.resources.settings_delete_body
import com.ahmetbozkan.fartmap.resources.settings_delete_cancel
import com.ahmetbozkan.fartmap.resources.settings_delete_confirm
import com.ahmetbozkan.fartmap.resources.settings_delete_title
import com.ahmetbozkan.fartmap.resources.settings_deleting_account
import com.ahmetbozkan.fartmap.resources.settings_draft_body
import com.ahmetbozkan.fartmap.resources.settings_draft_button
import com.ahmetbozkan.fartmap.resources.settings_draft_cleared
import com.ahmetbozkan.fartmap.resources.settings_draft_title
import com.ahmetbozkan.fartmap.resources.settings_section_account
import com.ahmetbozkan.fartmap.resources.settings_section_drafts
import com.ahmetbozkan.fartmap.resources.settings_section_privacy
import com.ahmetbozkan.fartmap.resources.settings_section_sounds
import com.ahmetbozkan.fartmap.resources.settings_sign_out
import com.ahmetbozkan.fartmap.resources.settings_sign_out_cancel
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_body
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_confirm
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_title
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_body
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_confirm
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_title
import com.ahmetbozkan.fartmap.resources.settings_signing_out
import com.ahmetbozkan.fartmap.resources.settings_sounds_body
import com.ahmetbozkan.fartmap.resources.settings_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Settings (STORY-01-07-01), pushed from Profile without the tab bar. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SettingsHost(
    onClose: () -> Unit,
    onOpenBlockedPeople: () -> Unit,
    onOpenComponentGallery: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenBlockedPeople by rememberUpdatedState(onOpenBlockedPeople)
    val currentOnOpenComponentGallery by rememberUpdatedState(onOpenComponentGallery)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SettingsEvent.Close -> currentOnClose()
                SettingsEvent.OpenBlockedPeople -> currentOnOpenBlockedPeople()
                SettingsEvent.OpenComponentGallery -> currentOnOpenComponentGallery()
                SettingsEvent.DraftCleared -> snackbar.showSnackbar(getString(Res.string.settings_draft_cleared))
                is SettingsEvent.ShowMessage -> snackbar.showSnackbar(getString(event.error.messageResource()))
            }
        }
    }
    BackHandler { viewModel.onAction(SettingsAction.Back) }
    SettingsScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
}

@Composable
fun SettingsScreen(
    state: SettingsState,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopBar(onBack = { onAction(SettingsAction.Back) })
                SettingsList(state = state, onAction = onAction)
            }
            SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    state.signOutPrompt?.let { prompt ->
        SignOutDialog(
            prompt = prompt,
            onConfirm = { onAction(SettingsAction.ConfirmSignOut) },
            onCancel = { onAction(SettingsAction.CancelSignOut) },
        )
    }
    if (state.deletePrompt) {
        DeleteAccountDialog(
            onConfirm = { onAction(SettingsAction.ConfirmDeleteAccount) },
            onCancel = { onAction(SettingsAction.CancelDeleteAccount) },
        )
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.topBarHeight).padding(horizontal = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Spacing.minTouchTarget)) {
            Icon(
                painter = painterResource(Res.drawable.ic_arrow_back),
                contentDescription = stringResource(Res.string.settings_back),
            )
        }
        Text(text = stringResource(Res.string.settings_title), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun SettingsList(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    val enabled = !state.busy
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        SectionHeader(Res.string.settings_section_sounds)
        SwitchCard(
            title = Res.string.log_sound_play_on_tap,
            body = Res.string.settings_sounds_body,
            checked = state.playMarkerSounds,
            enabled = enabled,
            onChange = { onAction(SettingsAction.SetPlayMarkerSounds(it)) },
        )
        SectionHeader(Res.string.settings_section_privacy)
        SwitchCard(
            title = Res.string.profile_telemetry_title,
            body = Res.string.profile_telemetry_body,
            checked = state.shareTelemetry,
            enabled = enabled,
            onChange = { onAction(SettingsAction.SetShareTelemetry(it)) },
        )
        ActionCard(
            title = Res.string.settings_blocked_title,
            body = Res.string.settings_blocked_body,
            button = Res.string.settings_blocked_button,
            enabled = enabled,
            onClick = { onAction(SettingsAction.OpenBlockedPeople) },
        )
        SectionHeader(Res.string.settings_section_drafts)
        ActionCard(
            title = Res.string.settings_draft_title,
            body = Res.string.settings_draft_body,
            button = Res.string.settings_draft_button,
            enabled = enabled,
            onClick = { onAction(SettingsAction.ClearDraft) },
        )
        SectionHeader(Res.string.settings_section_account)
        BusyButton(
            label = Res.string.settings_sign_out,
            busyLabel = Res.string.settings_signing_out,
            running = state.signingOut,
            enabled = enabled,
            onClick = { onAction(SettingsAction.SignOutTapped) },
        )
        BusyButton(
            label = Res.string.settings_delete_account,
            busyLabel = Res.string.settings_deleting_account,
            running = state.deletingAccount,
            enabled = enabled,
            destructive = true,
            onClick = { onAction(SettingsAction.DeleteAccountTapped) },
        )
        if (state.showComponentGallery) DevGalleryRow(onClick = { onAction(SettingsAction.OpenComponentGallery) })
    }
}

/** Dev builds only: opens the design-system component gallery. */
@Composable
private fun DevGalleryRow(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget)) {
        Text(stringResource(Res.string.component_gallery_entry))
    }
}

@Composable
private fun SectionHeader(title: StringResource) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = Spacing.sm).semantics { heading() },
    )
}

/** The whole row toggles and is announced as a switch. */
@Composable
private fun SwitchCard(
    title: StringResource,
    body: StringResource,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget)
                .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
                .padding(Spacing.cardPadding),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(body),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
            Switch(checked = checked, onCheckedChange = null, enabled = enabled)
        }
    }
}

@Composable
private fun ActionCard(
    title: StringResource,
    body: StringResource,
    button: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.cardPadding)) {
            Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            OutlinedButton(
                onClick = onClick,
                enabled = enabled,
                shape = PillShape,
                modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(button))
            }
        }
    }
}

/** Sign out and Delete account: a full-width outlined button that shows progress while its action runs. */
@Composable
private fun BusyButton(
    label: StringResource,
    busyLabel: StringResource,
    running: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    destructive: Boolean = false,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = PillShape,
        colors = if (destructive) {
            ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
        } else {
            ButtonDefaults.outlinedButtonColors()
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
    ) {
        if (running) {
            CircularProgressIndicator(
                strokeWidth = Spacing.xxs,
                modifier = Modifier.padding(end = Spacing.sm).size(Spacing.lg),
            )
            Text(stringResource(busyLabel))
        } else {
            Text(stringResource(label))
        }
    }
}

/** Two equal text buttons; the copy states the consequence and nothing nudges either way. */
@Composable
private fun DeleteAccountDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(Res.string.settings_delete_title)) },
        text = { Text(stringResource(Res.string.settings_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.settings_delete_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.settings_delete_cancel)) }
        },
    )
}

/** Two equal text buttons: the warning informs, it doesn't push (ADR-0018 §3/§4). */
@Composable
private fun SignOutDialog(prompt: SignOutPrompt, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val guest = prompt == SignOutPrompt.GUEST
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                stringResource(
                    if (guest) Res.string.settings_sign_out_guest_title else Res.string.settings_sign_out_linked_title,
                ),
            )
        },
        text = {
            Text(
                stringResource(
                    if (guest) Res.string.settings_sign_out_guest_body else Res.string.settings_sign_out_linked_body,
                ),
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    stringResource(
                        if (guest) {
                            Res.string.settings_sign_out_guest_confirm
                        } else {
                            Res.string.settings_sign_out_linked_confirm
                        },
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.settings_sign_out_cancel)) }
        },
    )
}

@Preview
@Composable
private fun SettingsScreenPreview() = FartMapTheme { SettingsScreen(SettingsState(), {}) }

@Preview
@Composable
private fun SettingsScreenSharingPreview() = FartMapTheme {
    SettingsScreen(SettingsState(playMarkerSounds = false, shareTelemetry = true), {})
}

@Preview
@Composable
private fun SettingsScreenGuestSignOutPreview() = FartMapTheme {
    SettingsScreen(SettingsState(signOutPrompt = SignOutPrompt.GUEST), {})
}

@Preview
@Composable
private fun SettingsScreenLinkedSignOutPreview() = FartMapTheme {
    SettingsScreen(SettingsState(signOutPrompt = SignOutPrompt.LINKED), {})
}

@Preview
@Composable
private fun SettingsScreenSigningOutPreview() = FartMapTheme { SettingsScreen(SettingsState(signingOut = true), {}) }

@Preview
@Composable
private fun SettingsScreenDeletePromptPreview() = FartMapTheme {
    SettingsScreen(SettingsState(deletePrompt = true), {})
}

@Preview
@Composable
private fun SettingsScreenDeletingPreview() = FartMapTheme {
    SettingsScreen(SettingsState(deletingAccount = true), {})
}
