package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.CollectionState
import com.ahmetbozkan.fartmap.core.design.components.CollectionTile
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.FartTextField
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameRules
import com.ahmetbozkan.fartmap.core.domain.profile.NameProblem
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.edit_profile_avatar_label
import com.ahmetbozkan.fartmap.resources.edit_profile_close
import com.ahmetbozkan.fartmap.resources.edit_profile_discard_body
import com.ahmetbozkan.fartmap.resources.edit_profile_discard_confirm
import com.ahmetbozkan.fartmap.resources.edit_profile_discard_keep
import com.ahmetbozkan.fartmap.resources.edit_profile_discard_title
import com.ahmetbozkan.fartmap.resources.edit_profile_name_banned
import com.ahmetbozkan.fartmap.resources.edit_profile_name_helper
import com.ahmetbozkan.fartmap.resources.edit_profile_name_label
import com.ahmetbozkan.fartmap.resources.edit_profile_name_limit
import com.ahmetbozkan.fartmap.resources.edit_profile_name_line_break
import com.ahmetbozkan.fartmap.resources.edit_profile_name_too_long
import com.ahmetbozkan.fartmap.resources.edit_profile_name_too_short
import com.ahmetbozkan.fartmap.resources.edit_profile_offline
import com.ahmetbozkan.fartmap.resources.edit_profile_save
import com.ahmetbozkan.fartmap.resources.edit_profile_save_failed
import com.ahmetbozkan.fartmap.resources.edit_profile_shuffle
import com.ahmetbozkan.fartmap.resources.edit_profile_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Edit profile sheet (edit-profile decisions 1–5): name with a counter and 🎲, the avatar grid, Save. Swiping it
 * away with unsaved changes (or while saving) is held back and goes through Close, which asks "Discard?".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditProfileSheet(state: EditProfileState, onAction: (EditProfileAction) -> Unit) {
    val current by rememberUpdatedState(state)
    val currentOnAction by rememberUpdatedState(onAction)
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            val hold = target == SheetValue.Hidden && (current.dirty || current.saving)
            if (hold) currentOnAction(EditProfileAction.Close)
            !hold
        },
    )
    FartBottomSheet(onDismiss = { onAction(EditProfileAction.Close) }, sheetState = sheetState) {
        EditProfileContent(state = state, onAction = onAction)
    }
    if (state.discardAsk) {
        FartDialog(
            title = stringResource(Res.string.edit_profile_discard_title),
            body = stringResource(Res.string.edit_profile_discard_body),
            confirmText = stringResource(Res.string.edit_profile_discard_confirm),
            onConfirm = { onAction(EditProfileAction.ConfirmDiscard) },
            dismissText = stringResource(Res.string.edit_profile_discard_keep),
            onDismiss = { onAction(EditProfileAction.KeepEditing) },
            destructive = true,
        )
    }
}

/** The sheet body, stateless (also used by the previews, which can't host a modal window). */
@Composable
internal fun EditProfileContent(
    state: EditProfileState,
    onAction: (EditProfileAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.sheetPadding)
            .padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.edit_profile_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            FartIconButton(
                icon = CLOSE_GLYPH,
                contentDescription = stringResource(Res.string.edit_profile_close),
                onClick = { onAction(EditProfileAction.Close) },
            )
        }
        if (!state.online) OfflineBanner(text = stringResource(Res.string.edit_profile_offline))
        NameRow(state, onAction)
        Text(
            text = stringResource(Res.string.edit_profile_avatar_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AvatarGrid(state, onAction)
        if (state.saveFailed) {
            Text(
                text = stringResource(Res.string.edit_profile_save_failed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        FartButton(
            text = stringResource(Res.string.edit_profile_save),
            onClick = { onAction(EditProfileAction.Save) },
            enabled = state.canSave,
            loading = state.saving,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun NameRow(state: EditProfileState, onAction: (EditProfileAction) -> Unit) {
    val locked = state.nameLocked || state.saving || !state.ready
    val problem = if (state.nameLocked) NameProblem.LIMIT else state.nameProblem
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Top) {
        FartTextField(
            value = state.name,
            onValueChange = { if (!locked) onAction(EditProfileAction.NameChanged(it)) },
            label = stringResource(Res.string.edit_profile_name_label),
            error = problem?.let { stringResource(it.message()) },
            helper = stringResource(Res.string.edit_profile_name_helper, state.nameLength, DisplayNameRules.MAX_LENGTH),
            singleLine = true,
            modifier = Modifier.weight(1f),
        )
        FartIconButton(
            icon = SHUFFLE_GLYPH,
            contentDescription = stringResource(Res.string.edit_profile_shuffle),
            onClick = { if (!locked) onAction(EditProfileAction.ShuffleName) },
            modifier = Modifier.padding(top = Spacing.sm),
        )
    }
}

@Composable
private fun AvatarGrid(state: EditProfileState, onAction: (EditProfileAction) -> Unit) {
    if (!state.avatarsLoaded) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            repeat(GRID_COLUMNS) { Skeleton(modifier = Modifier.width(TileSize).height(TileSize)) }
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        state.avatarOptions.chunked(GRID_COLUMNS).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { option -> AvatarTile(option, state.selectedAvatar, onAction) }
            }
        }
    }
}

@Composable
private fun AvatarTile(option: CosmeticOption, selected: String?, onAction: (EditProfileAction) -> Unit) {
    val tileState = when {
        option.isLocked -> CollectionState.Locked
        option.id == selected -> CollectionState.Equipped
        else -> CollectionState.Owned
    }
    CollectionTile(
        content = avatarArt(option.id),
        label = option.name,
        state = tileState,
        onClick = { onAction(EditProfileAction.AvatarTapped(option.id)) },
    )
}

private fun NameProblem.message(): StringResource = when (this) {
    NameProblem.TOO_SHORT -> Res.string.edit_profile_name_too_short
    NameProblem.TOO_LONG -> Res.string.edit_profile_name_too_long
    NameProblem.LINE_BREAK -> Res.string.edit_profile_name_line_break
    NameProblem.BANNED -> Res.string.edit_profile_name_banned
    NameProblem.LIMIT -> Res.string.edit_profile_name_limit
}

private const val CLOSE_GLYPH = "✕"
private const val SHUFFLE_GLYPH = "🎲"
private const val GRID_COLUMNS = 4
private val TileSize = 72.dp

private val previewOptions = listOf(
    CosmeticOption("avatar_free_bean", "Bean Bandit", isFree = true, isLocked = false),
    CosmeticOption("avatar_free_cloud", "Cloud Nine", isFree = true, isLocked = false),
    CosmeticOption("avatar_toot_bot", "Toot-Bot 3000", isFree = false, isLocked = false),
    CosmeticOption("avatar_gas_monarch", "The Gas Monarch", isFree = false, isLocked = true),
)

private val previewState = EditProfileState(
    ready = true,
    name = "Gassy Gecko 42",
    originalName = "Gassy Gecko 42",
    selectedAvatar = "avatar_free_bean",
    originalAvatar = "avatar_free_bean",
    avatarsLoaded = true,
    avatarOptions = previewOptions,
)

@Preview
@Composable
private fun EditProfileDefaultPreview() = FartMapTheme { EditProfileContent(previewState, onAction = {}) }

@Preview
@Composable
private fun EditProfileEditingPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(name = "Captain Toot", selectedAvatar = "avatar_toot_bot"), onAction = {})
}

@Preview
@Composable
private fun EditProfileInvalidPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(name = "Yo", nameProblem = NameProblem.TOO_SHORT), onAction = {})
}

@Preview
@Composable
private fun EditProfileLimitPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(renamesLeft = 0, selectedAvatar = "avatar_free_cloud"), onAction = {})
}

@Preview
@Composable
private fun EditProfileSavingPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(name = "Captain Toot", saving = true), onAction = {})
}

@Preview
@Composable
private fun EditProfileFailedPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(name = "Captain Toot", saveFailed = true), onAction = {})
}

@Preview
@Composable
private fun EditProfileOfflinePreview() = FartMapTheme {
    EditProfileContent(previewState.copy(name = "Captain Toot", online = false), onAction = {})
}

@Preview
@Composable
private fun EditProfileLoadingPreview() = FartMapTheme {
    EditProfileContent(previewState.copy(avatarsLoaded = false, avatarOptions = emptyList()), onAction = {})
}
