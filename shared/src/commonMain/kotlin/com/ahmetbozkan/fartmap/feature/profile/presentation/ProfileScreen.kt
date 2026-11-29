package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.LinkAccountCard
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_conflict
import com.ahmetbozkan.fartmap.resources.link_card_success
import com.ahmetbozkan.fartmap.resources.profile_settings_body
import com.ahmetbozkan.fartmap.resources.profile_settings_button
import com.ahmetbozkan.fartmap.resources.profile_settings_title
import com.ahmetbozkan.fartmap.resources.wardrobe_entry_body
import com.ahmetbozkan.fartmap.resources.wardrobe_entry_button
import com.ahmetbozkan.fartmap.resources.wardrobe_entry_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Collects the ViewModel, shows its snackbars and hosts the avatar picker plus the unlock sheet for a locked avatar.
 * The open unlock target is plain `remember` state (a rotation closes the sheet, one tap reopens it), as in the
 * Wardrobe. An unlock is reported by the sheet only from the server mirror, and the avatar is then worn.
 */
@Composable
fun ProfileRoute(
    onOpenWardrobe: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val currentOnOpenWardrobe by rememberUpdatedState(onOpenWardrobe)
    val currentOnOpenSettings by rememberUpdatedState(onOpenSettings)
    var unlockTarget by remember { mutableStateOf<UnlockTarget.Item?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                ProfileEvent.OpenWardrobe -> currentOnOpenWardrobe()
                ProfileEvent.OpenSettings -> currentOnOpenSettings()
                is ProfileEvent.OpenUnlock -> unlockTarget = event.target
                ProfileEvent.Linked -> snackbar.showSnackbar(getString(Res.string.link_card_success))
                ProfileEvent.LinkConflict -> snackbar.showSnackbar(getString(Res.string.link_card_conflict))
                is ProfileEvent.ShowMessage -> snackbar.showSnackbar(getString(event.error.messageResource()))
            }
        }
    }
    ProfileScreen(state = state, onAction = viewModel::onAction, snackbarHostState = snackbar, modifier = modifier)
    if (state.avatarPickerOpen) {
        AvatarPickerSheet(state = state, onAction = viewModel::onAction)
    }
    unlockTarget?.let { target ->
        CosmeticUnlockSheet(
            target = target,
            onDismiss = { unlockTarget = null },
            onUnlock = {
                unlockTarget = null
                viewModel.onAction(ProfileAction.AvatarUnlocked(it.id))
            },
        )
    }
}

/** The header with Edit avatar, then the guest link, Wardrobe and Settings cards. */
@Composable
fun ProfileScreen(
    state: ProfileState,
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            ProfileHeader(
                header = state.header,
                canEditAvatar = state.canEditAvatar,
                onEditAvatar = { onAction(ProfileAction.EditAvatar) },
            )
            if (state.canLink) {
                LinkAccountCard(linking = state.linking, onLink = { onAction(ProfileAction.LinkGoogle) })
            }
            EntryCard(
                title = Res.string.wardrobe_entry_title,
                body = Res.string.wardrobe_entry_body,
                button = Res.string.wardrobe_entry_button,
                onOpen = { onAction(ProfileAction.OpenWardrobe) },
            )
            EntryCard(
                title = Res.string.profile_settings_title,
                body = Res.string.profile_settings_body,
                button = Res.string.profile_settings_button,
                onOpen = { onAction(ProfileAction.OpenSettings) },
            )
        }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** An entry to a pushed screen: the Wardrobe (MON-01) or Settings (STORY-01-07-01). */
@Composable
private fun EntryCard(
    title: StringResource,
    body: StringResource,
    button: StringResource,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.cardPadding)) {
            Text(text = stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            OutlinedButton(
                onClick = onOpen,
                shape = PillShape,
                modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(button))
            }
        }
    }
}

private val loadedHeader = ProfileHeaderState(
    loaded = true,
    displayName = "Zesty Tuba 42",
    avatarId = "avatar_free_bean",
    avatarName = "Bean Bandit",
    fartCount = 12,
)

@Preview
@Composable
private fun ProfileScreenLoadingPreview() = FartMapTheme { ProfileScreen(ProfileState(), {}) }

@Preview
@Composable
private fun ProfileScreenGuestPreview() =
    FartMapTheme { ProfileScreen(ProfileState(canLink = true, header = loadedHeader), {}) }

@Preview
@Composable
private fun ProfileScreenLinkedDarkPreview() =
    FartMapTheme(darkTheme = true) { ProfileScreen(ProfileState(header = loadedHeader.copy(fartCount = 1)), {}) }

@Preview
@Composable
private fun ProfileScreenMissingProfilePreview() =
    FartMapTheme { ProfileScreen(ProfileState(header = ProfileHeaderState(loaded = true, fartCount = 0)), {}) }

@Preview
@Composable
private fun ProfileScreenGuestLinkingPreview() = FartMapTheme(darkTheme = true) {
    ProfileScreen(ProfileState(canLink = true, linking = true, header = loadedHeader), {})
}
