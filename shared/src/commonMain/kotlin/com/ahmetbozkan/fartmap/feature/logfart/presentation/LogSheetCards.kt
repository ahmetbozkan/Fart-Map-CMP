package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartChip
import com.ahmetbozkan.fartmap.core.design.components.FlavorStepper
import com.ahmetbozkan.fartmap.core.design.components.IntensitySlider
import com.ahmetbozkan.fartmap.core.design.components.SegmentedControl
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.messageResource
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.presentation.fart.IntensityWord
import com.ahmetbozkan.fartmap.core.presentation.fart.label
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.log_avatar_title
import com.ahmetbozkan.fartmap.resources.log_failed_title
import com.ahmetbozkan.fartmap.resources.log_flavor_title
import com.ahmetbozkan.fartmap.resources.log_intensity_header
import com.ahmetbozkan.fartmap.resources.log_intensity_title
import com.ahmetbozkan.fartmap.resources.log_locked
import com.ahmetbozkan.fartmap.resources.log_picker_all
import com.ahmetbozkan.fartmap.resources.log_picker_all_avatars
import com.ahmetbozkan.fartmap.resources.log_picker_all_sounds
import com.ahmetbozkan.fartmap.resources.log_restored
import com.ahmetbozkan.fartmap.resources.log_restored_discard
import com.ahmetbozkan.fartmap.resources.log_sound_none
import com.ahmetbozkan.fartmap.resources.log_sound_title
import com.ahmetbozkan.fartmap.resources.log_try_again
import com.ahmetbozkan.fartmap.resources.log_visibility_followers
import com.ahmetbozkan.fartmap.resources.log_visibility_followers_help
import com.ahmetbozkan.fartmap.resources.log_visibility_note
import com.ahmetbozkan.fartmap.resources.log_visibility_private
import com.ahmetbozkan.fartmap.resources.log_visibility_private_help
import com.ahmetbozkan.fartmap.resources.log_visibility_public
import com.ahmetbozkan.fartmap.resources.log_visibility_public_help
import com.ahmetbozkan.fartmap.resources.log_visibility_title
import com.ahmetbozkan.fartmap.resources.log_when_cancel
import com.ahmetbozkan.fartmap.resources.log_when_confirm
import com.ahmetbozkan.fartmap.resources.log_when_hour
import com.ahmetbozkan.fartmap.resources.log_when_morning
import com.ahmetbozkan.fartmap.resources.log_when_night
import com.ahmetbozkan.fartmap.resources.log_when_now
import com.ahmetbozkan.fartmap.resources.log_when_pick
import com.ahmetbozkan.fartmap.resources.log_when_picked
import com.ahmetbozkan.fartmap.resources.log_when_time_title
import com.ahmetbozkan.fartmap.resources.log_when_title
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/** One block of the sheet: a small title (with an optional [trailing] link), then its content. */
@Composable
internal fun SheetSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
    }
}

/** "All ›" on the avatar and sound rows (picker-sheet decision 1): opens that row's picker sheet. */
@Composable
private fun AllLink(type: CosmeticType, state: LogFartState, onAction: (LogFartAction) -> Unit) {
    val description = stringResource(
        if (type == CosmeticType.AVATAR) Res.string.log_picker_all_avatars else Res.string.log_picker_all_sounds,
    )
    val open = { onAction(LogFartAction.OpenPicker(type)) }
    // One node for screen readers: "See all avatars", not the arrow glyph's text.
    Box(
        modifier = Modifier.clearAndSetSemantics {
            contentDescription = description
            role = Role.Button
            if (state.isEditable) {
                onClick {
                    open()
                    true
                }
            } else {
                disabled()
            }
        },
    ) {
        FartButton(
            text = stringResource(Res.string.log_picker_all),
            onClick = open,
            variant = ButtonVariant.Text,
            size = ButtonSize.Small,
            enabled = state.isEditable,
        )
    }
}

/** "Picked up where you left off." with "Discard" (log-sheet decision 12). */
@Composable
internal fun RestoredNote(onDiscard: () -> Unit, enabled: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Text(
            text = stringResource(Res.string.log_restored),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        FartButton(
            text = stringResource(Res.string.log_restored_discard),
            onClick = onDiscard,
            variant = ButtonVariant.Text,
            size = ButtonSize.Small,
            enabled = enabled,
        )
    }
}

/** The failed hand-off: fields and draft are kept; "Try again" submits again. */
@Composable
internal fun FailedCard(error: AppError, onRetry: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(text = stringResource(Res.string.log_failed_title), style = MaterialTheme.typography.titleSmall)
            Text(text = stringResource(error.messageResource()), style = MaterialTheme.typography.bodyMedium)
            FartButton(
                text = stringResource(Res.string.log_try_again),
                onClick = onRetry,
                variant = ButtonVariant.Secondary,
                size = ButtonSize.Small,
            )
        }
    }
}

/** Unlocked first (free and owned), then locked: the order the row shows (log-sheet decision 6). */
private fun List<CosmeticOption>.rowOrder(): List<CosmeticOption> = sortedBy { it.isLocked }

/**
 * The avatar row: a tap on a locked avatar opens the unlock sheet (the ViewModel decides). Its "All ›" link opens the
 * avatar picker sheet (`screens/picker-sheet.md`). Same for sounds.
 */
@Composable
internal fun AvatarRow(state: LogFartState, onAction: (LogFartAction) -> Unit) {
    SheetSection(
        title = stringResource(Res.string.log_avatar_title),
        trailing = { AllLink(CosmeticType.AVATAR, state, onAction) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            state.avatars.rowOrder().forEach { option ->
                Avatar(
                    content = avatarGlyph(option.id),
                    selected = !option.isLocked && option.id == state.avatarId,
                    locked = option.isLocked,
                    label = option.name,
                    onClick = if (state.isEditable) {
                        { onAction(LogFartAction.AvatarSelected(option.id)) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
internal fun FlavorSection(flavor: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    SheetSection(title = stringResource(Res.string.log_flavor_title)) {
        FlavorStepper(selected = flavor, onSelect = { if (enabled) onSelect(it) })
    }
}

/** The slider with the fart-detail word for the current band in the header ("Rumble · 50"). */
@Composable
internal fun IntensitySection(intensity: Double, enabled: Boolean, onChange: (Float) -> Unit) {
    val percent = (intensity * PERCENT).roundToInt()
    val word = stringResource(IntensityWord.of(percent).label())
    SheetSection(title = stringResource(Res.string.log_intensity_title)) {
        Text(
            text = stringResource(Res.string.log_intensity_header, word, percent),
            style = MaterialTheme.typography.bodyMedium,
        )
        IntensitySlider(percent = percent, onChange = { if (enabled) onChange(it / PERCENT.toFloat()) })
    }
}

/** The "When" chips (log-sheet decision 5); "Pick…" opens the time picker, clamped to the last 24 h by the ViewModel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WhenSection(state: LogFartState, onAction: (LogFartAction) -> Unit) {
    // Plain remember: an open picker may close on a configuration change, which is harmless.
    var picking by remember { mutableStateOf(false) }
    val picked = state.whenChip == WhenChip.PICKED
    val pickedLabel = if (picked) {
        stringResource(Res.string.log_when_picked, clockText(state.timestampEpochMs, TimeZone.currentSystemDefault()))
    } else {
        stringResource(Res.string.log_when_pick)
    }
    SheetSection(title = stringResource(Res.string.log_when_title)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            listOf(WhenChip.JUST_NOW, WhenChip.HOUR_AGO, state.dayPart).forEach { chip ->
                FartChip(
                    label = stringResource(whenLabels.getValue(chip)),
                    selected = state.whenChip == chip,
                    onClick = { onAction(LogFartAction.WhenSelected(chip)) },
                    enabled = state.isEditable,
                )
            }
            FartChip(label = pickedLabel, selected = picked, onClick = { picking = true }, enabled = state.isEditable)
        }
    }
    if (picking) {
        val start = localTimeOf(state.timestampEpochMs, TimeZone.currentSystemDefault())
        val timeState = rememberTimePickerState(initialHour = start.hour, initialMinute = start.minute)
        AlertDialog(
            onDismissRequest = { picking = false },
            title = { Text(stringResource(Res.string.log_when_time_title)) },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    picking = false
                    onAction(LogFartAction.TimePicked(timeState.hour, timeState.minute))
                }) { Text(stringResource(Res.string.log_when_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(Res.string.log_when_cancel)) }
            },
        )
    }
}

private val whenLabels: Map<WhenChip, StringResource> = mapOf(
    WhenChip.JUST_NOW to Res.string.log_when_now,
    WhenChip.HOUR_AGO to Res.string.log_when_hour,
    WhenChip.MORNING to Res.string.log_when_morning,
    WhenChip.LAST_NIGHT to Res.string.log_when_night,
)

/** "No sound" first, then sounds (log-sheet decision 7); a tap selects and plays it once, a locked one unlocks. */
@Composable
internal fun SoundRow(state: LogFartState, onAction: (LogFartAction) -> Unit) {
    SheetSection(
        title = stringResource(Res.string.log_sound_title),
        trailing = { AllLink(CosmeticType.SOUND, state, onAction) },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FartChip(
                label = stringResource(Res.string.log_sound_none),
                selected = state.soundId == null,
                onClick = { onAction(LogFartAction.SoundSelected(null)) },
                enabled = state.isEditable,
            )
            state.sounds.rowOrder().forEach { option ->
                val label = if (option.isLocked) stringResource(Res.string.log_locked, option.name) else option.name
                FartChip(
                    label = label,
                    selected = !option.isLocked && option.id == state.soundId,
                    onClick = { onAction(LogFartAction.SoundSelected(option.id)) },
                    leading = if (option.isLocked) LOCK_GLYPH else PLAY_GLYPH,
                    enabled = state.isEditable,
                )
            }
        }
    }
}

private val visibilityLabels: Map<VisibilityMode, StringResource> = mapOf(
    VisibilityMode.PUBLIC to Res.string.log_visibility_public,
    VisibilityMode.FOLLOWERS to Res.string.log_visibility_followers,
    VisibilityMode.PRIVATE to Res.string.log_visibility_private,
)

private val visibilityHelp: Map<VisibilityMode, StringResource> = mapOf(
    VisibilityMode.PUBLIC to Res.string.log_visibility_public_help,
    VisibilityMode.FOLLOWERS to Res.string.log_visibility_followers_help,
    VisibilityMode.PRIVATE to Res.string.log_visibility_private_help,
)

/**
 * Only the allowed modes (13–17 and an unknown band never see Public), the explainer for the current one and the
 * privacy line (log-sheet decision 10). Nothing is drawn until the age band and the last choice load.
 */
@Composable
internal fun VisibilitySection(state: LogFartState, onSelect: (VisibilityMode) -> Unit) {
    val options = state.allowedVisibilities
    val current = state.visibility ?: return
    if (options.isEmpty()) return
    SheetSection(title = stringResource(Res.string.log_visibility_title)) {
        SegmentedControl(
            options = options.map { stringResource(visibilityLabels.getValue(it)) },
            selectedIndex = options.indexOf(current).coerceAtLeast(0),
            onSelect = { index -> if (state.isEditable) onSelect(options[index]) },
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(visibilityHelp.getValue(current)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = stringResource(Res.string.log_visibility_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private const val PERCENT = 100
private const val PLAY_GLYPH = "▶" // strings-ok: a glyph, not text
private const val LOCK_GLYPH = "🔒" // strings-ok: a glyph, not text
