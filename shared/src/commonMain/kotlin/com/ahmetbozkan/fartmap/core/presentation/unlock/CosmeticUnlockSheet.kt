package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The unlock sheet (`20-store/screens/unlock-sheet.md`) for a locked item or pack, and in the Store for any of them. Each open gets a fresh
 * [UnlockSheetViewModel]: the sheet provides its own [ViewModelStoreOwner], remembered per [UnlockTarget.key] and
 * cleared when the sheet leaves, so a reopened sheet never reuses an earlier step, one-shot event or analytics flag.
 * [onUnlock] fires only from the server's answer (see the ViewModel); the host closes the sheet then. [onLogWith] is
 * the Store's "Log with it".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CosmeticUnlockSheet(
    target: UnlockTarget,
    host: UnlockHost,
    onDismiss: () -> Unit,
    onUnlock: (UnlockTarget) -> Unit,
    modifier: Modifier = Modifier,
    onLogWith: (CosmeticPick) -> Unit = {},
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
        val viewModel: UnlockSheetViewModel = koinViewModel(key = target.key) { parametersOf(target, host) }
        val state by viewModel.state.collectAsStateWithLifecycle()
        val currentOnUnlock by rememberUpdatedState(onUnlock)
        val currentOnLogWith by rememberUpdatedState(onLogWith)
        LaunchedEffect(viewModel) {
            viewModel.events.collect { event ->
                when (event) {
                    is UnlockSheetEvent.PlaySound -> soundPlayer.play(event.soundId)
                    is UnlockSheetEvent.Unlocked -> currentOnUnlock(event.target)
                    is UnlockSheetEvent.LogWith -> currentOnLogWith(event.pick)
                }
            }
        }
        // Closing it on "It's yours." still counts as the unlock: the delayed event dies with the sheet.
        val dismiss = {
            if (state.step is UnlockStep.Unlocked && host != UnlockHost.STORE) currentOnUnlock(target) else onDismiss()
        }
        FartBottomSheet(
            onDismiss = dismiss,
            modifier = modifier,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            UnlockSheetContent(state = state, onAction = viewModel::onAction, onClose = dismiss)
        }
    }
}
