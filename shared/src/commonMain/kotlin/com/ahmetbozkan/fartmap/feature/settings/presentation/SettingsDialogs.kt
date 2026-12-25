package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.FartStackedDialog
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_button
import com.ahmetbozkan.fartmap.resources.paywall_restore_body
import com.ahmetbozkan.fartmap.resources.paywall_restore_title
import com.ahmetbozkan.fartmap.resources.settings_delete_body
import com.ahmetbozkan.fartmap.resources.settings_delete_cancel
import com.ahmetbozkan.fartmap.resources.settings_delete_confirm
import com.ahmetbozkan.fartmap.resources.settings_delete_title
import com.ahmetbozkan.fartmap.resources.settings_sign_out_cancel
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_body
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_confirm
import com.ahmetbozkan.fartmap.resources.settings_sign_out_guest_title
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_body
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_confirm
import com.ahmetbozkan.fartmap.resources.settings_sign_out_linked_title
import com.ahmetbozkan.fartmap.resources.unlock_not_now
import com.ahmetbozkan.fartmap.resources.unlock_restore_here
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SettingsDialogs(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    when (state.signOutPrompt) {
        SignOutPrompt.GUEST -> GuestSignOutDialog(onAction)
        SignOutPrompt.LINKED -> FartDialog(
            title = stringResource(Res.string.settings_sign_out_linked_title),
            body = stringResource(Res.string.settings_sign_out_linked_body),
            confirmText = stringResource(Res.string.settings_sign_out_linked_confirm),
            onConfirm = { onAction(SettingsAction.ConfirmSignOut) },
            dismissText = stringResource(Res.string.settings_sign_out_cancel),
            onDismiss = { onAction(SettingsAction.CancelSignOut) },
        )
        null -> Unit
    }
    if (state.restorePrompt) {
        FartDialog(
            title = stringResource(Res.string.paywall_restore_title),
            body = stringResource(Res.string.paywall_restore_body),
            confirmText = stringResource(Res.string.unlock_restore_here),
            onConfirm = { onAction(SettingsAction.ConfirmRestore) },
            dismissText = stringResource(Res.string.unlock_not_now),
            onDismiss = { onAction(SettingsAction.CancelRestore) },
        )
    }
    if (state.deletePrompt) {
        FartDialog(
            title = stringResource(Res.string.settings_delete_title),
            body = stringResource(Res.string.settings_delete_body),
            confirmText = stringResource(Res.string.settings_delete_confirm),
            onConfirm = { onAction(SettingsAction.ConfirmDeleteAccount) },
            dismissText = stringResource(Res.string.settings_delete_cancel),
            onDismiss = { onAction(SettingsAction.CancelDeleteAccount) },
            destructive = true,
        )
    }
}

/** The warning informs, it doesn't push (ADR-0018 §3/§4): the way out and the way to keep everything, one tap each. */
@Composable
private fun GuestSignOutDialog(onAction: (SettingsAction) -> Unit) = FartStackedDialog(
    title = stringResource(Res.string.settings_sign_out_guest_title),
    body = stringResource(Res.string.settings_sign_out_guest_body),
    onDismiss = { onAction(SettingsAction.CancelSignOut) },
) {
    FartButton(
        text = stringResource(Res.string.link_card_button),
        onClick = { onAction(SettingsAction.LinkGoogle) },
        variant = ButtonVariant.Tonal,
        modifier = Modifier.fillMaxWidth(),
    )
    FartButton(
        text = stringResource(Res.string.settings_sign_out_guest_confirm),
        onClick = { onAction(SettingsAction.ConfirmSignOut) },
        variant = ButtonVariant.Secondary,
        modifier = Modifier.fillMaxWidth(),
    )
    FartButton(
        text = stringResource(Res.string.settings_sign_out_cancel),
        onClick = { onAction(SettingsAction.CancelSignOut) },
        variant = ButtonVariant.Text,
        modifier = Modifier.fillMaxWidth(),
    )
}
