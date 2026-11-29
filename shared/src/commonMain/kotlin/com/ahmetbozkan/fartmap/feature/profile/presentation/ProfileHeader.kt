package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.AvatarSize
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.ic_lock
import com.ahmetbozkan.fartmap.resources.profile_avatar_loading
import com.ahmetbozkan.fartmap.resources.profile_avatar_locked
import com.ahmetbozkan.fartmap.resources.profile_avatar_sheet_title
import com.ahmetbozkan.fartmap.resources.profile_edit_avatar
import com.ahmetbozkan.fartmap.resources.profile_fart_count
import com.ahmetbozkan.fartmap.resources.profile_fart_count_failed
import com.ahmetbozkan.fartmap.resources.profile_fart_count_loading
import com.ahmetbozkan.fartmap.resources.profile_name_loading
import com.ahmetbozkan.fartmap.resources.profile_name_pending
import com.ahmetbozkan.fartmap.resources.profile_wearing
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The profile header (PROFILE-02 light): avatar, name, the avatar worn and the fart count, then Edit avatar. There is
 * no avatar art yet, so the circle shows the name's first letter (DesignSpecification.md §9.8 fallback).
 */
@Composable
internal fun ProfileHeader(
    header: ProfileHeaderState,
    canEditAvatar: Boolean,
    onEditAvatar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val name = when {
        !header.loaded -> stringResource(Res.string.profile_name_loading)
        header.displayName == null -> stringResource(Res.string.profile_name_pending)
        else -> header.displayName
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.lg)) {
            AvatarCircle(initial = header.displayName?.firstOrNull()?.uppercaseChar())
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() },
                )
                header.avatarName?.let {
                    Text(
                        text = stringResource(Res.string.profile_wearing, it),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                val count = header.fartCount
                Text(
                    text = when {
                        count != null -> pluralStringResource(Res.plurals.profile_fart_count, count, count)
                        header.fartCountFailed -> stringResource(Res.string.profile_fart_count_failed)
                        else -> stringResource(Res.string.profile_fart_count_loading)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        OutlinedButton(
            onClick = onEditAvatar,
            enabled = canEditAvatar,
            shape = PillShape,
            modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
        ) {
            Text(stringResource(Res.string.profile_edit_avatar))
        }
    }
}

/** Decorative: the name next to it carries the meaning. */
@Composable
private fun AvatarCircle(initial: Char?) {
    Box(
        modifier = Modifier
            .size(AvatarSize.profileHeader)
            .background(color = MaterialTheme.colorScheme.primaryContainer, shape = CircleShape)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial?.toString().orEmpty(),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

/** "Pick your look": the shared picker options as radio rows; locked rows carry the lock and open the unlock sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AvatarPickerSheet(state: ProfileState, onAction: (ProfileAction) -> Unit) {
    ModalBottomSheet(onDismissRequest = { onAction(ProfileAction.DismissAvatarPicker) }) {
        AvatarPickerContent(
            loaded = state.avatarOptionsLoaded,
            options = state.avatarOptions,
            currentId = state.header.avatarId,
            onTap = { onAction(ProfileAction.AvatarTapped(it)) },
        )
    }
}

/** The sheet body, stateless (also used by the previews, which can't host a modal window). */
@Composable
internal fun AvatarPickerContent(
    loaded: Boolean,
    options: List<CosmeticOption>,
    currentId: String?,
    onTap: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.sheetPadding).padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text(
            text = stringResource(Res.string.profile_avatar_sheet_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(bottom = Spacing.sm).semantics { heading() },
        )
        if (!loaded) {
            LoadingState(modifier = Modifier.fillMaxWidth())
            Text(text = stringResource(Res.string.profile_avatar_loading), style = MaterialTheme.typography.bodyMedium)
        } else {
            options.forEach { option ->
                AvatarRow(option = option, selected = option.id == currentId, onTap = { onTap(option.id) })
            }
        }
    }
}

@Composable
private fun AvatarRow(option: CosmeticOption, selected: Boolean, onTap: () -> Unit) {
    val lockedState = stringResource(Res.string.profile_avatar_locked)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onTap)
            .semantics { if (option.isLocked) stateDescription = lockedState },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = option.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (option.isLocked) {
            Icon(painterResource(Res.drawable.ic_lock), contentDescription = null, modifier = Modifier.size(Spacing.lg))
        }
    }
}

private val previewOptions = listOf(
    CosmeticOption("avatar_free_bean", "Bean Bandit", isFree = true, isLocked = false),
    CosmeticOption("avatar_free_cloud", "Cloud Nine", isFree = true, isLocked = false),
    CosmeticOption("avatar_king", "The Gas King", isFree = false, isLocked = true),
)

@Preview
@Composable
private fun AvatarPickerPreview() = FartMapTheme {
    AvatarPickerContent(loaded = true, options = previewOptions, currentId = "avatar_free_bean", onTap = {})
}

@Preview
@Composable
private fun AvatarPickerLoadingPreview() = FartMapTheme(darkTheme = true) {
    AvatarPickerContent(loaded = false, options = emptyList(), currentId = null, onTap = {})
}
