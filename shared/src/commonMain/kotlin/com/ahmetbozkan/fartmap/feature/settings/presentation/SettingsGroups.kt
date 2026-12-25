package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.presentation.paywall.longText
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_button
import com.ahmetbozkan.fartmap.resources.log_sound_play_on_tap
import com.ahmetbozkan.fartmap.resources.paywall_link_missing
import com.ahmetbozkan.fartmap.resources.paywall_paid_until
import com.ahmetbozkan.fartmap.resources.paywall_privacy
import com.ahmetbozkan.fartmap.resources.paywall_terms
import com.ahmetbozkan.fartmap.resources.settings_ad_privacy
import com.ahmetbozkan.fartmap.resources.settings_ad_privacy_body
import com.ahmetbozkan.fartmap.resources.settings_all_access
import com.ahmetbozkan.fartmap.resources.settings_blocked_title
import com.ahmetbozkan.fartmap.resources.settings_contact
import com.ahmetbozkan.fartmap.resources.settings_contact_body
import com.ahmetbozkan.fartmap.resources.settings_delete_account
import com.ahmetbozkan.fartmap.resources.settings_deleting_account
import com.ahmetbozkan.fartmap.resources.settings_following
import com.ahmetbozkan.fartmap.resources.settings_following_body
import com.ahmetbozkan.fartmap.resources.settings_follows
import com.ahmetbozkan.fartmap.resources.settings_follows_body
import com.ahmetbozkan.fartmap.resources.settings_guest
import com.ahmetbozkan.fartmap.resources.settings_guest_body
import com.ahmetbozkan.fartmap.resources.settings_linked
import com.ahmetbozkan.fartmap.resources.settings_linked_body
import com.ahmetbozkan.fartmap.resources.settings_phone_silent
import com.ahmetbozkan.fartmap.resources.settings_phone_silent_button
import com.ahmetbozkan.fartmap.resources.settings_reactions
import com.ahmetbozkan.fartmap.resources.settings_reactions_body
import com.ahmetbozkan.fartmap.resources.settings_restoring
import com.ahmetbozkan.fartmap.resources.settings_section_account
import com.ahmetbozkan.fartmap.resources.settings_section_help
import com.ahmetbozkan.fartmap.resources.settings_section_map
import com.ahmetbozkan.fartmap.resources.settings_section_notifications
import com.ahmetbozkan.fartmap.resources.settings_section_privacy
import com.ahmetbozkan.fartmap.resources.settings_section_purchases
import com.ahmetbozkan.fartmap.resources.settings_sign_out
import com.ahmetbozkan.fartmap.resources.settings_signing_out
import com.ahmetbozkan.fartmap.resources.settings_sounds_body
import com.ahmetbozkan.fartmap.resources.settings_telemetry
import com.ahmetbozkan.fartmap.resources.settings_telemetry_body
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.unlock_restore
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AccountGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    GroupTitle(Res.string.settings_section_account)
    SettingsPanel {
        if (state.isGuest) {
            SettingsRow(
                title = stringResource(Res.string.settings_guest),
                body = stringResource(Res.string.settings_guest_body),
            ) {
                FartButton(
                    text = stringResource(Res.string.link_card_button),
                    onClick = { onAction(SettingsAction.LinkGoogle) },
                    variant = ButtonVariant.Tonal,
                    size = ButtonSize.Small,
                    enabled = !state.busy,
                    loading = state.isLinking,
                )
            }
        } else {
            SettingsRow(
                title = stringResource(Res.string.settings_linked),
                body = stringResource(Res.string.settings_linked_body),
            )
        }
    }
}

@Composable
internal fun PurchasesGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    if (state.allAccessUntil == null && !state.canRestore) return
    GroupTitle(Res.string.settings_section_purchases)
    SettingsPanel {
        state.allAccessUntil?.let {
            LinkRow(
                title = stringResource(Res.string.settings_all_access),
                body = stringResource(Res.string.paywall_paid_until, it.longText()),
                enabled = !state.busy,
                onClick = { onAction(SettingsAction.OpenAllAccess) },
            )
            if (state.canRestore) RowDivider()
        }
        if (state.canRestore) {
            val title = if (state.isRestoring) Res.string.settings_restoring else Res.string.unlock_restore
            LinkRow(
                title = stringResource(title),
                enabled = !state.busy && !state.isRestoring,
                running = state.isRestoring,
                onClick = { onAction(SettingsAction.RestoreTapped) },
            )
        }
    }
}

@Composable
internal fun NotificationsGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    GroupTitle(Res.string.settings_section_notifications)
    if (state.isPhoneSilent) PhoneSilentNotice(state, onAction)
    SettingsPanel {
        if (state.notifications == null) {
            ChoicesPlaceholder()
        } else {
            NotificationSwitches(state.notifications, !state.busy, onAction)
        }
    }
}

@Composable
private fun PhoneSilentNotice(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Notice(stringResource(Res.string.settings_phone_silent), modifier = Modifier.weight(1f))
        FartButton(
            text = stringResource(Res.string.settings_phone_silent_button),
            onClick = { onAction(SettingsAction.TurnOnNotifications) },
            variant = ButtonVariant.Tonal,
            size = ButtonSize.Small,
            enabled = !state.busy,
        )
    }
}

@Composable
private fun NotificationSwitches(choices: NotificationChoices, enabled: Boolean, onAction: (SettingsAction) -> Unit) {
    SwitchRow(
        title = Res.string.settings_reactions,
        body = Res.string.settings_reactions_body,
        checked = choices.reactions,
        enabled = enabled,
        onChange = { onAction(SettingsAction.SetNotifications(NotificationKind.REACTIONS, it)) },
    )
    RowDivider()
    SwitchRow(
        title = Res.string.settings_follows,
        body = Res.string.settings_follows_body,
        checked = choices.follows,
        enabled = enabled,
        onChange = { onAction(SettingsAction.SetNotifications(NotificationKind.FOLLOWS, it)) },
    )
}

/** Never a guessed "on": two grey bars until the account's choice is known. */
@Composable
private fun ColumnScope.ChoicesPlaceholder() {
    val loading = stringResource(Res.string.state_loading)
    SettingsRow(modifier = Modifier.clearAndSetSemantics { contentDescription = loading }) {
        Skeleton(Modifier.fillMaxWidth(FIRST_BAR).height(Spacing.lg))
    }
    RowDivider()
    SettingsRow(modifier = Modifier.clearAndSetSemantics { }) {
        Skeleton(Modifier.fillMaxWidth(SECOND_BAR).height(Spacing.lg))
    }
}

private const val FIRST_BAR = 0.55f
private const val SECOND_BAR = 0.42f

@Composable
internal fun MapGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    GroupTitle(Res.string.settings_section_map)
    SettingsPanel {
        SwitchRow(
            title = Res.string.log_sound_play_on_tap,
            body = Res.string.settings_sounds_body,
            checked = state.playMarkerSounds,
            enabled = !state.busy,
            onChange = { onAction(SettingsAction.SetPlayMarkerSounds(it)) },
        )
    }
}

@Composable
internal fun PrivacyGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    val enabled = !state.busy
    GroupTitle(Res.string.settings_section_privacy)
    SettingsPanel {
        SwitchRow(
            title = Res.string.settings_telemetry,
            body = Res.string.settings_telemetry_body,
            checked = state.shareTelemetry,
            enabled = enabled,
            onChange = { onAction(SettingsAction.SetShareTelemetry(it)) },
        )
        if (state.showAdPrivacy) {
            RowDivider()
            LinkRow(
                title = stringResource(Res.string.settings_ad_privacy),
                body = stringResource(Res.string.settings_ad_privacy_body),
                enabled = enabled,
                onClick = { onAction(SettingsAction.OpenAdPrivacy) },
            )
        }
        RowDivider()
        LinkRow(
            title = stringResource(Res.string.settings_following),
            body = stringResource(Res.string.settings_following_body),
            enabled = enabled,
            onClick = { onAction(SettingsAction.OpenFollowing) },
        )
        RowDivider()
        LinkRow(
            title = stringResource(Res.string.settings_blocked_title),
            enabled = enabled,
            onClick = { onAction(SettingsAction.OpenBlockedPeople) },
        )
    }
}

private class HelpRow(
    val address: AddressRow,
    val title: StringResource,
    val action: SettingsAction,
    val body: StringResource? = null,
)

@Composable
internal fun HelpGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    val rows = listOf(
        HelpRow(
            address = state.contact,
            title = Res.string.settings_contact,
            action = SettingsAction.ContactUs,
            body = Res.string.settings_contact_body,
        ),
        HelpRow(state.terms, Res.string.paywall_terms, SettingsAction.OpenLegalPage(LegalPage.TERMS)),
        HelpRow(state.privacy, Res.string.paywall_privacy, SettingsAction.OpenLegalPage(LegalPage.PRIVACY)),
    ).filter { it.address != AddressRow.HIDDEN }
    if (rows.isEmpty()) return
    GroupTitle(Res.string.settings_section_help)
    SettingsPanel {
        rows.forEachIndexed { index, row ->
            if (index > 0) RowDivider()
            val title = stringResource(row.title)
            val isReady = row.address == AddressRow.READY
            LinkRow(
                title = if (isReady) title else stringResource(Res.string.paywall_link_missing, title),
                body = row.body?.let { stringResource(it) },
                enabled = isReady && !state.busy,
                onClick = { onAction(row.action) },
            )
        }
    }
}

@Composable
internal fun LeavingGroup(state: SettingsState, onAction: (SettingsAction) -> Unit) {
    SettingsPanel(Modifier.padding(top = Spacing.xl)) {
        LinkRow(
            title = stringResource(
                if (state.signingOut) Res.string.settings_signing_out else Res.string.settings_sign_out,
            ),
            enabled = !state.busy,
            running = state.signingOut,
            hasArrow = false,
            onClick = { onAction(SettingsAction.SignOutTapped) },
        )
        RowDivider()
        LinkRow(
            title = stringResource(
                if (state.deletingAccount) Res.string.settings_deleting_account else Res.string.settings_delete_account,
            ),
            enabled = !state.busy,
            running = state.deletingAccount,
            hasArrow = false,
            color = MaterialTheme.colorScheme.error,
            onClick = { onAction(SettingsAction.DeleteAccountTapped) },
        )
    }
}
