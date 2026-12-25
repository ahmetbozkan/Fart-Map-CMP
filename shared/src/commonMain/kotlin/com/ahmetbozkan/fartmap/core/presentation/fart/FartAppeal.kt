package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.EmailDraft
import com.ahmetbozkan.fartmap.core.platform.SupportContact
import com.ahmetbozkan.fartmap.core.presentation.AddressRow
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.rowFor
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.fart_detail_appeal_copied
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.viewmodel.koinViewModel

/** "Ask us to look" on the hidden banner. [isMissing] is the dev app without a support address. */
data class FartAppeal(val isMissing: Boolean, val onAsk: () -> Unit)

data class FartAppealState(val row: AddressRow)

sealed interface FartAppealAction {
    data class Ask(val fartId: String) : FartAppealAction
}

sealed interface FartAppealEvent {
    data object Copied : FartAppealEvent
}

/**
 * Hands an appeal over to the mail app (settings-safety decision 4). We read the mail, so its fixed lines aren't
 * translated. Nothing is stored and nothing about the user is filled in.
 */
class FartAppealViewModel(
    private val support: SupportContact,
    private val contact: ContactHandoff,
    environment: AppEnvironment,
) : StateViewModel<FartAppealState, FartAppealAction, FartAppealEvent>(
    FartAppealState(environment.rowFor(support.email)),
) {
    override fun onAction(action: FartAppealAction) {
        when (action) {
            is FartAppealAction.Ask -> ask(action.fartId)
        }
    }

    private fun ask(fartId: String) {
        val address = support.email ?: return
        val reference = "Fart reference: $fartId"
        val draft = EmailDraft(
            to = address,
            subject = SUBJECT,
            body = "\n\n\n$reference\n$APP_NAME ${contact.appVersion}",
        )
        viewModelScope.launch {
            if (!contact.compose(draft)) {
                contact.copy("$address\n$reference")
                sendEvent(FartAppealEvent.Copied)
            }
        }
    }

    private companion object {
        const val APP_NAME = "Fart Map"
        const val SUBJECT = "Please look at my hidden fart"
    }
}

/** The appeal for the open fart, or null where the link is hidden. [snackbar] says when there was no mail app. A sheet
 * that is sliding away (not [isLive]) keeps the link, so nothing jumps, but it does nothing. */
@Composable
internal fun fartAppeal(
    fartId: String,
    snackbar: SnackbarHostState,
    isLive: Boolean,
    viewModel: FartAppealViewModel = koinViewModel(),
): FartAppeal? {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel, snackbar) {
        viewModel.events.collect { event ->
            when (event) {
                FartAppealEvent.Copied -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(getString(Res.string.fart_detail_appeal_copied))
                }
            }
        }
    }
    if (state.row == AddressRow.HIDDEN) return null
    return FartAppeal(
        isMissing = state.row == AddressRow.MISSING,
        onAsk = { if (isLive) viewModel.onAction(FartAppealAction.Ask(fartId)) },
    )
}

@Preview
@Composable
private fun HiddenBannerAppealPreview() = FartMapTheme {
    Surface {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            HiddenBanner(appeal = FartAppeal(isMissing = false, onAsk = {}))
            HiddenBanner(appeal = FartAppeal(isMissing = true, onAsk = {}))
            HiddenBanner(byFilter = true)
        }
    }
}
