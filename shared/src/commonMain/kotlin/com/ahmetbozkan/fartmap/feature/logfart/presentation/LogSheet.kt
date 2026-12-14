package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatch
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.core.platform.StaticMapHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.ic_close
import com.ahmetbozkan.fartmap.resources.log_adjust_cancel
import com.ahmetbozkan.fartmap.resources.log_adjust_confirm
import com.ahmetbozkan.fartmap.resources.log_adjust_hint
import com.ahmetbozkan.fartmap.resources.log_adjust_leash
import com.ahmetbozkan.fartmap.resources.log_close
import com.ahmetbozkan.fartmap.resources.log_cooldown
import com.ahmetbozkan.fartmap.resources.log_offline_hint
import com.ahmetbozkan.fartmap.resources.log_submit
import com.ahmetbozkan.fartmap.resources.log_submitting
import com.ahmetbozkan.fartmap.resources.log_title
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The sheet's scrolling body (`screens/log-sheet.md` decision 1): location, avatar and flavor first (the opening
 * height), then intensity, when, story, sound and visibility. "Let It Rip" is not in here: [LogDock] pins it.
 */
@Composable
fun LogSheetContent(
    state: LogFartState,
    mapHost: MapHost,
    onAction: (LogFartAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.log_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { onAction(LogFartAction.Close) }, modifier = Modifier.size(Spacing.minTouchTarget)) {
                Icon(painterResource(Res.drawable.ic_close), contentDescription = stringResource(Res.string.log_close))
            }
        }
        if (state.restoredDraft) {
            RestoredNote(onDiscard = { onAction(LogFartAction.DiscardDraft) }, enabled = state.isEditable)
        }
        state.error?.takeIf { state.status == LogStatus.FAILED }?.let { error ->
            FailedCard(error = error, onRetry = { onAction(LogFartAction.Submit) })
        }
        LocationCard(state = state, mapHost = mapHost, onAction = onAction)
        AvatarRow(state = state, onAction = onAction)
        FlavorSection(
            flavor = state.flavor,
            enabled = state.isEditable,
            onSelect = { onAction(LogFartAction.FlavorSelected(it)) },
        )
        IntensitySection(
            intensity = state.intensity,
            enabled = state.isEditable,
            onChange = { onAction(LogFartAction.IntensityChanged(it)) },
        )
        WhenSection(state = state, onAction = onAction)
        StorySection(state = state, onChange = { onAction(LogFartAction.DescriptionChanged(it)) })
        SoundRow(state = state, onAction = onAction)
        VisibilitySection(state = state, onSelect = { onAction(LogFartAction.VisibilitySelected(it)) })
    }
}

/**
 * The pinned bottom of the sheet: the offline line, then "Let It Rip", which counts down while the 60 s throttle runs
 * (decision 4) and is off while anything blocks the log (no fix, a banned word, adjusting).
 */
@Composable
fun LogDock(state: LogFartState, onAction: (LogFartAction) -> Unit, modifier: Modifier = Modifier) {
    val uploading = state.status == LogStatus.UPLOADING
    val text = when {
        state.cooldownSeconds > 0 ->
            pluralStringResource(Res.plurals.log_cooldown, state.cooldownSeconds, state.cooldownSeconds)
        uploading -> stringResource(Res.string.log_submitting)
        else -> stringResource(Res.string.log_submit)
    }
    Column(
        modifier = modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.screenEdge, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (state.isOffline) {
            Text(
                text = stringResource(Res.string.log_offline_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FartButton(
            text = text,
            onClick = { onAction(LogFartAction.Submit) },
            enabled = state.canSubmit,
            loading = uploading,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Adjust mode's bar (decision 3): the hint, "Cancel" and "Use this spot". The map behind does the rest. */
@Composable
fun AdjustBar(onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.screenEdge),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                text = stringResource(Res.string.log_adjust_hint),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                FartButton(
                    text = stringResource(Res.string.log_adjust_cancel),
                    onClick = onCancel,
                    variant = ButtonVariant.Secondary,
                    modifier = Modifier.weight(1f),
                )
                FartButton(
                    text = stringResource(Res.string.log_adjust_confirm),
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** The "500 m leash" chip over the map while adjusting. */
@Composable
fun LeashChip(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.log_adjust_leash),
        style = MaterialTheme.typography.labelLarge,
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, PillShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
    )
}

private val previewFix = DeviceLocation(lat = 41.0082, lng = 28.9784)
private val previewState = LogFartState(
    location = LocationStep.Resolved(previewFix, LocationSource.DEVICE),
    deviceFix = previewFix,
    visibility = VisibilityMode.PUBLIC,
    allowedVisibilities = listOf(VisibilityMode.PUBLIC, VisibilityMode.FOLLOWERS, VisibilityMode.PRIVATE),
    sounds = listOf(
        CosmeticOption("sound_free_toot", "Toot", isFree = true, isLocked = false), // strings-ok: preview data
        CosmeticOption("sound_tuba", "Tuba", isFree = false, isLocked = true), // strings-ok: preview data
    ),
)

@Composable
private fun SheetPreview(state: LogFartState) = FartMapTheme {
    Surface {
        Column {
            LogSheetContent(state = state, mapHost = StaticMapHost, onAction = {}, modifier = Modifier.weight(1f))
            LogDock(state = state, onAction = {})
        }
    }
}

@Preview
@Composable
private fun LogSheetResolvedPreview() = SheetPreview(previewState)

@Preview
@Composable
private fun LogSheetLocatingPreview() = SheetPreview(previewState.copy(location = LocationStep.Locating))

@Preview
@Composable
private fun LogSheetNotAskedPreview() =
    SheetPreview(previewState.copy(location = LocationStep.Missing(MissingReason.NEEDS_PERMISSION)))

@Preview
@Composable
private fun LogSheetBlockedPreview() =
    SheetPreview(previewState.copy(location = LocationStep.Missing(MissingReason.BLOCKED)))

@Preview
@Composable
private fun LogSheetTimeoutPreview() =
    SheetPreview(previewState.copy(location = LocationStep.Missing(MissingReason.UNAVAILABLE)))

@Preview
@Composable
private fun LogSheetApproximatePreview() = SheetPreview(
    previewState.copy(
        location = LocationStep.Resolved(
            DeviceLocation(previewFix.lat, previewFix.lng, isApproximate = true),
            LocationSource.DEVICE,
        ),
    ),
)

@Preview
@Composable
private fun LogSheetRestoredPreview() = SheetPreview(previewState.copy(restoredDraft = true, isDirty = true))

@Preview
@Composable
private fun LogSheetCooldownPreview() = SheetPreview(previewState.copy(cooldownSeconds = 42))

@Preview
@Composable
private fun LogSheetBannedWordPreview() = SheetPreview(
    previewState.copy(
        description = "what the heck", // strings-ok: preview data
        storyFlags = listOf(BannedTermMatch(term = "heck", start = 9, end = 13)), // strings-ok: preview data
    ),
)

@Preview
@Composable
private fun LogSheetOfflinePreview() = SheetPreview(previewState.copy(isOffline = true))

@Preview
@Composable
private fun LogSheetFailedPreview() =
    SheetPreview(previewState.copy(status = LogStatus.FAILED, error = AppError.NetworkUnavailable))

@Preview
@Composable
private fun LogSheetTeenPreview() = SheetPreview(
    previewState.copy(
        visibility = VisibilityMode.FOLLOWERS,
        allowedVisibilities = listOf(VisibilityMode.FOLLOWERS, VisibilityMode.PRIVATE),
    ),
)

@Preview
@Composable
private fun AdjustBarPreview() = FartMapTheme {
    Column {
        LeashChip()
        AdjustBar(onConfirm = {}, onCancel = {})
    }
}
