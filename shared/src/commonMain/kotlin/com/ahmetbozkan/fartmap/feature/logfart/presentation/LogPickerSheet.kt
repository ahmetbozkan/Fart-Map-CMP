package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.LockBadge
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.withState
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_locked
import com.ahmetbozkan.fartmap.resources.log_picker_avatar_title
import com.ahmetbozkan.fartmap.resources.log_picker_done
import com.ahmetbozkan.fartmap.resources.log_picker_preview
import com.ahmetbozkan.fartmap.resources.log_picker_sound_title
import com.ahmetbozkan.fartmap.resources.log_picker_unlock_more
import com.ahmetbozkan.fartmap.resources.log_picker_yours
import com.ahmetbozkan.fartmap.resources.log_sound_none
import org.jetbrains.compose.resources.stringResource

/**
 * The "All" picker sheet (`screens/picker-sheet.md`) for [LogFartState.picker], over the log sheet. "Yours" (free and
 * owned), then "Unlock more" (locked) when anything is locked. Picks go through the log sheet's own actions, so the
 * ViewModel decides: a usable avatar selects and closes the sheet, a sound selects, plays and stays, a locked item
 * opens the unlock sheet on top. Swipe down, back or "Done" sends [LogFartAction.ClosePicker].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LogPickerSheet(state: LogFartState, onAction: (LogFartAction) -> Unit) {
    val type = state.picker ?: return
    FartBottomSheet(onDismiss = { onAction(LogFartAction.ClosePicker) }) {
        PickerContent(type = type, state = state, onAction = onAction)
    }
}

/** The sheet body, stateless (the previews can't host a modal window). */
@Composable
internal fun PickerContent(type: CosmeticType, state: LogFartState, onAction: (LogFartAction) -> Unit) {
    val options = if (type == CosmeticType.AVATAR) state.avatars else state.sounds
    val (locked, yours) = options.partition { it.isLocked }
    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = if (type == CosmeticType.AVATAR) {
                Res.string.log_picker_avatar_title
            } else {
                Res.string.log_picker_sound_title
            }
            Text(
                text = stringResource(title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            if (type == CosmeticType.SOUND) {
                FartButton(
                    text = stringResource(Res.string.log_picker_done),
                    onClick = { onAction(LogFartAction.ClosePicker) },
                    variant = ButtonVariant.Text,
                    size = ButtonSize.Small,
                )
            }
        }
        PickerSectionTitle(stringResource(Res.string.log_picker_yours))
        if (type == CosmeticType.AVATAR) {
            AvatarGrid(yours, state, onAction)
        } else {
            SoundList(yours, state, onAction, withNone = true)
        }
        if (locked.isNotEmpty()) {
            PickerSectionTitle(stringResource(Res.string.log_picker_unlock_more))
            if (type == CosmeticType.AVATAR) {
                AvatarGrid(locked, state, onAction)
            } else {
                SoundList(locked, state, onAction, withNone = false)
            }
        }
    }
}

@Composable
private fun PickerSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Spacing.xs),
    )
}

/** Three columns, the name under each avatar; the selected one sits on the primary container. */
@Composable
private fun AvatarGrid(options: List<CosmeticOption>, state: LogFartState, onAction: (LogFartAction) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        options.chunked(GRID_COLUMNS).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                row.forEach { option ->
                    AvatarCell(
                        option = option,
                        selected = !option.isLocked && option.id == state.avatarId,
                        onClick = { onAction(LogFartAction.AvatarSelected(option.id)) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun AvatarCell(option: CosmeticOption, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier.clip(MaterialTheme.shapes.medium)
            .then(if (selected) Modifier.background(colors.primaryContainer) else Modifier)
            .padding(vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        // The avatar carries the name, selected and locked states for screen readers; the caption is visual only.
        Avatar(
            content = avatarArt(option.id),
            selected = selected,
            locked = option.isLocked,
            label = option.name,
            onClick = onClick,
        )
        Text(
            text = option.name,
            style = MaterialTheme.typography.labelMedium,
            color = if (option.isLocked) colors.onSurfaceVariant else colors.onSurface,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** "No sound" first (in "Yours"), then one row per sound; locked rows get their own ▶ preview button. */
@Composable
private fun SoundList(
    options: List<CosmeticOption>,
    state: LogFartState,
    onAction: (LogFartAction) -> Unit,
    withNone: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth().selectableGroup()) {
        if (withNone) {
            PickerSoundRow(
                name = stringResource(Res.string.log_sound_none),
                glyph = MUTE_GLYPH,
                selected = state.soundId == null,
                locked = false,
                onClick = { onAction(LogFartAction.SoundSelected(null)) },
            )
        }
        options.forEach { option ->
            val preview: (() -> Unit)? = if (option.isLocked && hasBundledSound(option.id)) {
                { onAction(LogFartAction.PreviewSound(option.id)) }
            } else {
                null
            }
            PickerSoundRow(
                name = option.name,
                glyph = if (option.isLocked && preview == null) null else PLAY_GLYPH,
                selected = !option.isLocked && option.id == state.soundId,
                locked = option.isLocked,
                onClick = { onAction(LogFartAction.SoundSelected(option.id)) },
                onPreview = preview,
            )
        }
    }
}

/**
 * One sound: tapping the row selects and plays a usable sound, or opens the unlock sheet for a locked one. A locked
 * sound's ▶ ([onPreview]) is its own button beside the row, so screen readers reach it, and plays it without selecting.
 */
@Suppress("LongParameterList") // one row, every part named
@Composable
private fun PickerSoundRow(
    name: String,
    glyph: String?,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit,
    onPreview: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val description = withState(name, if (locked) stringResource(Res.string.component_locked) else null)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget).clip(MaterialTheme.shapes.medium)
            .then(if (selected) Modifier.background(colors.primaryContainer) else Modifier)
            .padding(horizontal = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (onPreview != null) {
            val previewLabel = stringResource(Res.string.log_picker_preview, name)
            IconButton(
                onClick = onPreview,
                modifier = Modifier.size(Spacing.minTouchTarget).semantics { contentDescription = previewLabel },
            ) {
                Text(text = PLAY_GLYPH, color = colors.secondary, modifier = Modifier.clearAndSetSemantics {})
            }
        }
        Row(
            modifier = Modifier.weight(1f).heightIn(min = Spacing.minTouchTarget)
                .selectable(selected = selected, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (onPreview == null) {
                Box(modifier = Modifier.size(Spacing.minTouchTarget), contentAlignment = Alignment.Center) {
                    if (glyph != null) Text(text = glyph, modifier = Modifier.clearAndSetSemantics {})
                }
            }
            Text(
                text = name,
                style = MaterialTheme.typography.titleSmall,
                color = if (locked) colors.onSurfaceVariant else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when {
                locked -> LockBadge()
                selected -> Text(
                    text = CHECK_GLYPH,
                    color = colors.primary,
                    modifier = Modifier.clearAndSetSemantics {},
                )
            }
        }
    }
}

private const val GRID_COLUMNS = 3
private const val PLAY_GLYPH = "▶" // strings-ok: a glyph, not text
private const val MUTE_GLYPH = "🔇" // strings-ok: a glyph, not text
private const val CHECK_GLYPH = "✓" // strings-ok: a glyph, not text

private val previewAvatars = listOf(
    CosmeticOption("avatar_free_bean", "Bean Bandit", isFree = true, isLocked = false), // strings-ok: preview data
    CosmeticOption("avatar_free_cloud", "Cloud Nine", isFree = true, isLocked = false), // strings-ok: preview data
    CosmeticOption(
        "avatar_gas_monarch",
        "The Gas Monarch", // strings-ok: preview data
        isFree = false,
        isLocked = true,
    ),
)
private val previewSounds = listOf(
    CosmeticOption("sound_free_classic", "The Classic", isFree = true, isLocked = false), // strings-ok: preview data
    CosmeticOption("sound_paid_tuba", "Tuba Solo", isFree = false, isLocked = true), // strings-ok: preview data
)
private val previewState = LogFartState(
    avatars = previewAvatars,
    sounds = previewSounds,
    avatarId = "avatar_free_bean",
    soundId = "sound_free_classic",
)

@Composable
private fun PickerPreview(type: CosmeticType, state: LogFartState = previewState) = FartMapTheme {
    Surface { PickerContent(type = type, state = state, onAction = {}) }
}

@Preview
@Composable
private fun AvatarPickerPreview() = PickerPreview(CosmeticType.AVATAR)

@Preview
@Composable
private fun AvatarPickerNothingLockedPreview() =
    PickerPreview(CosmeticType.AVATAR, previewState.copy(avatars = previewAvatars.filterNot { it.isLocked }))

@Preview
@Composable
private fun SoundPickerPreview() = PickerPreview(CosmeticType.SOUND)
