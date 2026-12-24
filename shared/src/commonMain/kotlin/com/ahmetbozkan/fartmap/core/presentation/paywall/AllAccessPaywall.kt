package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.components.FullScreenOverlay
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.PaywallSource
import com.ahmetbozkan.fartmap.core.presentation.FreshViewModelOwner
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The all-access paywall, or a subscriber's status page (`20-store/screens/paywall.md`), over whatever opened it.
 * Only ever opened by a tap. [returnTo] names the place [onClose] leads back to.
 */
@Composable
fun AllAccessPaywall(
    source: PaywallSource,
    returnTo: UnlockHost,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = FreshViewModelOwner(key = source) {
    val viewModel: PaywallViewModel = koinViewModel { parametersOf(source, returnTo) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pages = LocalUriHandler.current
    LaunchedEffect(viewModel, pages) {
        viewModel.events.collect { event ->
            when (event) {
                is PaywallEvent.OpenUrl -> try {
                    pages.openUri(event.url)
                } catch (_: IllegalArgumentException) {
                    // No app can open web pages. The ViewModel logs it and says so.
                    viewModel.onAction(PaywallAction.PageNotOpened)
                }
            }
        }
    }
    val close = {
        viewModel.onAction(PaywallAction.Closed)
        onClose()
    }
    FullScreenOverlay(onDismiss = close, modifier = modifier) {
        PaywallScreen(state = state, onAction = viewModel::onAction, onClose = close)
    }
}
