package com.ahmetbozkan.fartmap.core.presentation.starter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import org.koin.compose.viewmodel.koinViewModel

/**
 * The one-time starter pack sheet over the map (`20-store/screens/starter-pack.md`). [isCalm]: the Map tab is in front
 * with nothing open on it; an app in the background never counts as calm. [StarterOfferViewModel] decides the rest.
 */
@Composable
internal fun StarterOffer(isCalm: Boolean, viewModel: StarterOfferViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var isResumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        isResumed = true
        onPauseOrDispose { isResumed = false }
    }
    val mayShow = isCalm && isResumed
    LaunchedEffect(viewModel, mayShow) { viewModel.onAction(StarterOfferAction.CalmChanged(mayShow)) }
    state.offered?.let { pack ->
        CosmeticUnlockSheet(
            target = pack,
            host = UnlockHost.STARTER,
            onDismiss = { viewModel.onAction(StarterOfferAction.Closed(unlocked = false)) },
            onUnlock = { viewModel.onAction(StarterOfferAction.Closed(unlocked = true)) },
        )
    }
}
