package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.localizedList
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.unlock_buy
import com.ahmetbozkan.fartmap.resources.unlock_close
import com.ahmetbozkan.fartmap.resources.unlock_hear_it
import com.ahmetbozkan.fartmap.resources.unlock_kind_avatar
import com.ahmetbozkan.fartmap.resources.unlock_kind_pack
import com.ahmetbozkan.fartmap.resources.unlock_kind_sound
import com.ahmetbozkan.fartmap.resources.unlock_missing_body
import com.ahmetbozkan.fartmap.resources.unlock_missing_title
import com.ahmetbozkan.fartmap.resources.unlock_offline
import com.ahmetbozkan.fartmap.resources.unlock_pack_contents
import com.ahmetbozkan.fartmap.resources.unlock_success
import com.ahmetbozkan.fartmap.resources.unlock_till_soon
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The cosmetic unlock sheet (`CosmeticUnlockSheet.md`) for a locked item or pack. Each open gets a fresh
 * [UnlockSheetViewModel]: the sheet provides its own [ViewModelStoreOwner], remembered per [UnlockTarget.key] and
 * cleared when the sheet leaves, so a reopened sheet never reuses an earlier phase, one-shot event or analytics flag.
 * [onUnlock] fires only from the server mirror (see the ViewModel); the host closes the sheet then.
 */
@Composable
fun CosmeticUnlockSheet(
    target: UnlockTarget,
    onDismiss: () -> Unit,
    onUnlock: (UnlockTarget) -> Unit,
    modifier: Modifier = Modifier,
    soundPlayer: SoundPlayer = koinInject(),
) {
    val store = remember(target.key) { ViewModelStore() }
    DisposableEffect(store) { onDispose { store.clear() } }
    val owner = remember(store) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
        val viewModel: UnlockSheetViewModel = koinViewModel(key = target.key) { parametersOf(target) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val currentOnUnlock by rememberUpdatedState(onUnlock)
        LaunchedEffect(viewModel) {
            viewModel.events.collect { event ->
                when (event) {
                    is UnlockSheetEvent.PlaySound -> soundPlayer.play(event.soundId)
                    is UnlockSheetEvent.Unlocked -> currentOnUnlock(event.target)
                }
            }
        }
        // Closing it during "It's yours." still counts as the unlock: the delayed event dies with the sheet.
        val dismiss = { if (state.phase == UnlockPhase.UNLOCKED) currentOnUnlock(target) else onDismiss() }
        UnlockSheetModal(state = state, onAction = viewModel::onAction, onDismiss = dismiss, modifier = modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnlockSheetModal(
    state: UnlockSheetState,
    onAction: (UnlockSheetAction) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, modifier = modifier) {
        UnlockSheetContent(state = state, onAction = onAction, onClose = onDismiss)
    }
}

/** The sheet body, stateless (also used by the previews, which can't host a modal window). */
@Composable
fun UnlockSheetContent(
    state: UnlockSheetState,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.sheetPadding).padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        when (state.phase) {
            UnlockPhase.LOADING -> Loading(onClose)
            UnlockPhase.MISSING -> Missing(onClose)
            UnlockPhase.READY, UnlockPhase.OFFLINE, UnlockPhase.UNLOCKED -> state.preview?.let {
                TargetPreview(it, onHear = { onAction(UnlockSheetAction.PreviewSound) })
                Footer(state.phase)
            }
        }
    }
}

@Composable
private fun TargetPreview(preview: UnlockPreview, onHear: () -> Unit) = Column(
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    Text(
        text = stringResource(
            when (preview.itemType) {
                CosmeticType.AVATAR -> Res.string.unlock_kind_avatar
                CosmeticType.SOUND -> Res.string.unlock_kind_sound
                null -> Res.string.unlock_kind_pack
            },
        ),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(text = preview.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
    preview.description?.let { Text(text = it, style = MaterialTheme.typography.bodyLarge) }
    if (preview.itemNames.isNotEmpty()) {
        Text(
            text = stringResource(Res.string.unlock_pack_contents, localizedList(preview.itemNames)),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (preview.soundId != null) {
        OutlinedButton(onClick = onHear, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
            Text(stringResource(Res.string.unlock_hear_it))
        }
    }
}

@Composable
private fun Footer(phase: UnlockPhase) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    if (phase == UnlockPhase.UNLOCKED) {
        Text(
            text = stringResource(Res.string.unlock_success),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    } else {
        // Buy stays visible but disabled until purchases exist (STORY-01-06-03): never a made-up price.
        Button(
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
        ) {
            Text(stringResource(Res.string.unlock_buy))
        }
        val note = if (phase == UnlockPhase.OFFLINE) Res.string.unlock_offline else Res.string.unlock_till_soon
        Text(
            text = stringResource(note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The catalog may never arrive (a failing read is retried silently), so loading always offers a way out. */
@Composable
private fun Loading(onClose: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    LoadingState(modifier = Modifier.fillMaxWidth())
    TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
        Text(stringResource(Res.string.unlock_close))
    }
}

@Composable
private fun Missing(onClose: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
    Text(
        text = stringResource(Res.string.unlock_missing_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Text(text = stringResource(Res.string.unlock_missing_body), style = MaterialTheme.typography.bodyLarge)
    TextButton(onClick = onClose, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
        Text(stringResource(Res.string.unlock_close))
    }
}

private val previewSound = UnlockPreview(CosmeticType.SOUND, "Tuba Solo", "Brass section, one member.", soundId = "s")

@Preview
@Composable
private fun UnlockSheetLoadingPreview() = FartMapTheme {
    UnlockSheetContent(UnlockSheetState(), onAction = {}, onClose = {})
}

@Preview
@Composable
private fun UnlockSheetReadySoundPreview() = FartMapTheme {
    UnlockSheetContent(UnlockSheetState(UnlockPhase.READY, previewSound), onAction = {}, onClose = {})
}

@Preview
@Composable
private fun UnlockSheetReadyPackPreview() = FartMapTheme {
    val pack = UnlockPreview(null, "The Royal Court", "Crowns for bums.", itemNames = listOf("King", "Trumpet"))
    UnlockSheetContent(UnlockSheetState(UnlockPhase.READY, pack), onAction = {}, onClose = {})
}

@Preview
@Composable
private fun UnlockSheetOfflinePreview() = FartMapTheme {
    UnlockSheetContent(UnlockSheetState(UnlockPhase.OFFLINE, previewSound), onAction = {}, onClose = {})
}

@Preview
@Composable
private fun UnlockSheetUnlockedPreview() = FartMapTheme {
    UnlockSheetContent(UnlockSheetState(UnlockPhase.UNLOCKED, previewSound), onAction = {}, onClose = {})
}

@Preview
@Composable
private fun UnlockSheetMissingPreview() = FartMapTheme {
    UnlockSheetContent(UnlockSheetState(UnlockPhase.MISSING), onAction = {}, onClose = {})
}
