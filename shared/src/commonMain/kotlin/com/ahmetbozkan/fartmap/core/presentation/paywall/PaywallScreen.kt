package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_button
import com.ahmetbozkan.fartmap.resources.paywall_already_subscribed
import com.ahmetbozkan.fartmap.resources.paywall_back_to_log
import com.ahmetbozkan.fartmap.resources.paywall_back_to_profile
import com.ahmetbozkan.fartmap.resources.paywall_back_to_store
import com.ahmetbozkan.fartmap.resources.paywall_bought_stays
import com.ahmetbozkan.fartmap.resources.paywall_can_close
import com.ahmetbozkan.fartmap.resources.paywall_late
import com.ahmetbozkan.fartmap.resources.paywall_link_line
import com.ahmetbozkan.fartmap.resources.paywall_manage
import com.ahmetbozkan.fartmap.resources.paywall_manage_keeps
import com.ahmetbozkan.fartmap.resources.paywall_opening
import com.ahmetbozkan.fartmap.resources.paywall_paid_until
import com.ahmetbozkan.fartmap.resources.paywall_payment_pending
import com.ahmetbozkan.fartmap.resources.paywall_restore_body
import com.ahmetbozkan.fartmap.resources.paywall_restore_title
import com.ahmetbozkan.fartmap.resources.paywall_subscribe_month
import com.ahmetbozkan.fartmap.resources.paywall_subscribe_year
import com.ahmetbozkan.fartmap.resources.paywall_thanks_body
import com.ahmetbozkan.fartmap.resources.paywall_thanks_title
import com.ahmetbozkan.fartmap.resources.store_all_access
import com.ahmetbozkan.fartmap.resources.store_all_access_on
import com.ahmetbozkan.fartmap.resources.unlock_close
import com.ahmetbozkan.fartmap.resources.unlock_done
import com.ahmetbozkan.fartmap.resources.unlock_no_price
import com.ahmetbozkan.fartmap.resources.unlock_not_now
import com.ahmetbozkan.fartmap.resources.unlock_offline
import com.ahmetbozkan.fartmap.resources.unlock_restore
import com.ahmetbozkan.fartmap.resources.unlock_restore_here
import com.ahmetbozkan.fartmap.resources.unlock_restoring
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val CLOSE_GLYPH = "✕" // strings-ok: a glyph; the button has its own description

/** The whole page, stateless. */
@Composable
fun PaywallScreen(
    state: PaywallState,
    onAction: (PaywallAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.sheetPadding, vertical = Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        if (state.step == PaywallStep.SUBSCRIBED) {
            Thanks(state, onAction, onClose)
        } else {
            Box(modifier = Modifier.fillMaxWidth()) {
                FartIconButton(CLOSE_GLYPH, stringResource(Res.string.unlock_close), onClose)
            }
            AvatarParade(state.avatarIds)
            if (state.step == PaywallStep.ACTIVE) Status(state, onAction) else Offer(state, onAction, onClose)
        }
    }
    state.restoreQuestion?.let { RestoreDialog(it, onAction) }
}

// Selling it.

@Composable
private fun ColumnScope.Offer(state: PaywallState, onAction: (PaywallAction) -> Unit, onClose: () -> Unit) {
    PageTitle(stringResource(Res.string.store_all_access))
    PlanPoints()
    if (state.boughtCount > 0) {
        Line(pluralStringResource(Res.plurals.paywall_bought_stays, state.boughtCount, state.boughtCount))
    }
    val isSelling = when (state.step) {
        PaywallStep.LOADING, PaywallStep.CHOOSING, PaywallStep.IN_STORE -> true
        else -> false
    }
    if (isSelling) PlanCards(state, onSelect = { onAction(PaywallAction.Select(it)) })
    // Always composed, so a screen reader announces what changes inside it.
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) { OfferMessage(state) }
    if (isSelling) SubscribeButton(state, onAction) else WaitingButtons(state.step, onAction, onClose)
    if (isSelling && state.plans !is PlansState.Unavailable) RenewalTerms(state)
    LegalRow(state, onAction)
}

@Composable
private fun ColumnScope.OfferMessage(state: PaywallState) {
    when (state.step) {
        PaywallStep.UNLOCKING -> {
            Waiting(stringResource(Res.string.paywall_opening))
            Line(stringResource(Res.string.paywall_can_close))
        }
        PaywallStep.RESTORING -> Waiting(stringResource(Res.string.unlock_restoring))
        PaywallStep.LATE -> Notice(stringResource(Res.string.paywall_late))
        PaywallStep.PAYMENT_PENDING -> Notice(stringResource(Res.string.paywall_payment_pending))
        else -> when {
            state.isOffline -> Line(stringResource(Res.string.unlock_offline))
            state.plans == PlansState.Unavailable -> Line(stringResource(Res.string.unlock_no_price))
        }
    }
    state.note?.let { Notice(it.text()) }
    if (state.isRestoring) Waiting(stringResource(Res.string.unlock_restoring))
}

@Composable
private fun SubscribeButton(state: PaywallState, onAction: (PaywallAction) -> Unit) {
    val plan = state.selectedPlan
    when {
        plan != null -> {
            val pattern = when (state.selected) {
                PlanPeriod.ANNUAL -> Res.string.paywall_subscribe_year
                PlanPeriod.MONTHLY -> Res.string.paywall_subscribe_month
            }
            WideButton(
                text = stringResource(pattern, plan.price),
                onClick = { onAction(PaywallAction.Subscribe) },
                enabled = !state.isOffline && !state.isRestoring && state.step != PaywallStep.LOADING,
                loading = state.step == PaywallStep.IN_STORE,
            )
        }
        state.plans == PlansState.Loading && !state.isOffline ->
            Skeleton(modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget))
    }
}

/** Never a second "Subscribe" while one is on its way. */
@Composable
private fun WaitingButtons(step: PaywallStep, onAction: (PaywallAction) -> Unit, onClose: () -> Unit) {
    if (step == PaywallStep.LATE) {
        WideButton(
            text = stringResource(Res.string.unlock_restore),
            onClick = { onAction(PaywallAction.Restore) },
            variant = ButtonVariant.Secondary,
        )
    }
    if (step == PaywallStep.LATE || step == PaywallStep.PAYMENT_PENDING) {
        WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Text)
    }
}

// Having it.

@Composable
private fun ColumnScope.Status(state: PaywallState, onAction: (PaywallAction) -> Unit) {
    PageTitle(stringResource(Res.string.store_all_access_on))
    state.paidUntil?.let {
        Text(
            text = stringResource(Res.string.paywall_paid_until, it.longText()),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
    PlanPoints()
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.note?.let { Notice(it.text()) }
        if (state.isRestoring) Waiting(stringResource(Res.string.unlock_restoring))
    }
    WideButton(
        text = stringResource(Res.string.paywall_manage),
        onClick = { onAction(PaywallAction.OpenPage(PaywallPage.SUBSCRIPTIONS)) },
        variant = ButtonVariant.Secondary,
    )
    FinePrint(stringResource(state.brand.opensText()))
    FinePrint(stringResource(Res.string.paywall_manage_keeps))
    LegalRow(state, onAction)
}

@Composable
private fun ColumnScope.Thanks(state: PaywallState, onAction: (PaywallAction) -> Unit, onClose: () -> Unit) {
    ThanksHeader(state)
    PageTitle(stringResource(Res.string.paywall_thanks_title))
    Text(
        text = stringResource(Res.string.paywall_thanks_body),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    if (state.isGuest) Line(stringResource(Res.string.paywall_link_line))
    state.note?.let { Notice(it.text()) }
    WideButton(
        text = stringResource(
            when (state.returnTo) {
                UnlockHost.LOG -> Res.string.paywall_back_to_log
                UnlockHost.STORE -> Res.string.paywall_back_to_store
                UnlockHost.PROFILE -> Res.string.paywall_back_to_profile
                // Never opened from the starter pack; only here to keep the `when` exhaustive.
                UnlockHost.SETTINGS, UnlockHost.STARTER -> Res.string.unlock_done
            },
        ),
        onClick = onClose,
        enabled = !state.isLinking,
    )
    if (state.isGuest) {
        WideButton(
            text = stringResource(Res.string.link_card_button),
            onClick = { onAction(PaywallAction.LinkAccount) },
            variant = ButtonVariant.Secondary,
            loading = state.isLinking,
        )
    }
}

@Composable
private fun RestoreDialog(question: RestoreQuestion, onAction: (PaywallAction) -> Unit) = FartDialog(
    title = stringResource(Res.string.paywall_restore_title),
    body = stringResource(
        when (question) {
            RestoreQuestion.TAPPED -> Res.string.paywall_restore_body
            RestoreQuestion.ALREADY_SUBSCRIBED -> Res.string.paywall_already_subscribed
        },
    ),
    confirmText = stringResource(Res.string.unlock_restore_here),
    onConfirm = { onAction(PaywallAction.ConfirmRestore) },
    dismissText = stringResource(Res.string.unlock_not_now),
    onDismiss = { onAction(PaywallAction.DeclineRestore) },
)
