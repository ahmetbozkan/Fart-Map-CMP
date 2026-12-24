package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.FreshViewModelOwner
import com.ahmetbozkan.fartmap.core.presentation.paywall.AllAccessPaywall
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The unlock sheet (`20-store/screens/unlock-sheet.md`) for a locked item or pack, and in the Store for any of them. Each open gets a fresh
 * [UnlockSheetViewModel]: [FreshViewModelOwner] keeps it per [UnlockTarget.key] and clears it when the sheet
 * leaves, so a reopened sheet never reuses an earlier step, one-shot event or analytics flag.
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
    FreshViewModelOwner(key = target.key) {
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
            if (host == UnlockHost.STARTER) {
                StarterPackContent(state = state, onAction = viewModel::onAction, onClose = dismiss)
            } else {
                UnlockSheetContent(state = state, onAction = viewModel::onAction, onClose = dismiss)
            }
        }
        if (state.isPaywallOpen) {
            AllAccessPaywall(
                source = AnalyticsEvent.PaywallSource.UNLOCK_SHEET,
                returnTo = host,
                onClose = { viewModel.onAction(UnlockSheetAction.PaywallClosed) },
            )
        }
    }
}
