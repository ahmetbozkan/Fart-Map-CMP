package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.paywall_a_month
import com.ahmetbozkan.fartmap.resources.paywall_a_year
import com.ahmetbozkan.fartmap.resources.paywall_annual
import com.ahmetbozkan.fartmap.resources.paywall_cancel_app_store
import com.ahmetbozkan.fartmap.resources.paywall_cancel_play
import com.ahmetbozkan.fartmap.resources.paywall_link_missing
import com.ahmetbozkan.fartmap.resources.paywall_monthly
import com.ahmetbozkan.fartmap.resources.paywall_opens_app_store
import com.ahmetbozkan.fartmap.resources.paywall_opens_play
import com.ahmetbozkan.fartmap.resources.paywall_privacy
import com.ahmetbozkan.fartmap.resources.paywall_renews
import com.ahmetbozkan.fartmap.resources.paywall_renews_month
import com.ahmetbozkan.fartmap.resources.paywall_renews_year
import com.ahmetbozkan.fartmap.resources.paywall_restore
import com.ahmetbozkan.fartmap.resources.paywall_save
import com.ahmetbozkan.fartmap.resources.paywall_terms
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val PlanMinHeight = 64.dp
private val OutlineWidth = 1.5.dp

@Composable
internal fun PlanCards(state: PaywallState, onSelect: (PlanPeriod) -> Unit) = Column(
    modifier = Modifier.fillMaxWidth().selectableGroup(),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    when (val plans = state.plans) {
        PlansState.Loading -> if (!state.isOffline) {
            repeat(PlanPeriod.entries.size) {
                Skeleton(modifier = Modifier.fillMaxWidth().heightIn(min = PlanMinHeight))
            }
        }
        is PlansState.Ready -> plans.plans.forEach { plan ->
            PlanCard(
                plan = plan,
                savingPercent = plans.savingPercent.takeIf { plan.period == PlanPeriod.ANNUAL },
                isSelected = plan.period == state.selected,
                isEnabled = state.step == PaywallStep.CHOOSING,
                onSelect = { plan.period?.let(onSelect) },
            )
        }
        PlansState.Unavailable -> Unit
    }
}

@Composable
private fun PlanCard(
    plan: StoreProduct,
    savingPercent: Int?,
    isSelected: Boolean,
    isEnabled: Boolean,
    onSelect: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    val isAnnual = plan.period == PlanPeriod.ANNUAL
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = PlanMinHeight)
            .clip(shape)
            .background(if (isSelected) colors.surfaceContainerHigh else colors.surfaceContainer, shape)
            .border(OutlineWidth, if (isSelected) colors.primary else colors.outlineVariant, shape)
            .selectable(isSelected, enabled = isEnabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = isSelected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (isAnnual) Res.string.paywall_annual else Res.string.paywall_monthly),
                style = MaterialTheme.typography.titleMedium,
            )
            savingPercent?.let {
                Text(
                    text = stringResource(Res.string.paywall_save, it),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.primary,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = plan.price,
                style = MaterialTheme.typography.titleMedium,
                fontFamily = NumericFamily,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                text = stringResource(if (isAnnual) Res.string.paywall_a_year else Res.string.paywall_a_month),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

// Small print.

@Composable
internal fun RenewalTerms(state: PaywallState) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val renews = when (state.selectedPlan?.period) {
        PlanPeriod.ANNUAL -> Res.string.paywall_renews_year
        PlanPeriod.MONTHLY -> Res.string.paywall_renews_month
        null -> Res.string.paywall_renews
    }
    FinePrint(stringResource(renews))
    FinePrint(
        stringResource(
            when (state.brand) {
                StoreBrand.GOOGLE_PLAY -> Res.string.paywall_cancel_play
                StoreBrand.APP_STORE -> Res.string.paywall_cancel_app_store
            },
        ),
    )
}

internal fun StoreBrand.opensText(): StringResource = when (this) {
    StoreBrand.GOOGLE_PLAY -> Res.string.paywall_opens_play
    StoreBrand.APP_STORE -> Res.string.paywall_opens_app_store
}

@Composable
internal fun LegalRow(state: PaywallState, onAction: (PaywallAction) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.Center,
    itemVerticalAlignment = Alignment.CenterVertically,
) {
    val canRestore = !state.isRestoring && when (state.step) {
        PaywallStep.CHOOSING, PaywallStep.LATE, PaywallStep.PAYMENT_PENDING, PaywallStep.ACTIVE -> true
        else -> false
    }
    SmallLink(stringResource(Res.string.paywall_restore), canRestore) { onAction(PaywallAction.Restore) }
    PageLink(Res.string.paywall_terms, state.links.termsUrl, state.showsMissingLinks) {
        onAction(PaywallAction.OpenPage(PaywallPage.TERMS))
    }
    PageLink(Res.string.paywall_privacy, state.links.privacyUrl, state.showsMissingLinks) {
        onAction(PaywallAction.OpenPage(PaywallPage.PRIVACY))
    }
}

@Composable
private fun PageLink(name: StringResource, url: String?, showsMissing: Boolean, onOpen: () -> Unit) {
    val text = stringResource(name)
    when {
        url != null -> SmallLink(text, isEnabled = true, onOpen)
        showsMissing -> SmallLink(stringResource(Res.string.paywall_link_missing, text), isEnabled = false, onOpen)
    }
}

@Composable
private fun SmallLink(text: String, isEnabled: Boolean, onClick: () -> Unit) = FartButton(
    text = text,
    onClick = onClick,
    variant = ButtonVariant.Text,
    size = ButtonSize.Small,
    enabled = isEnabled,
)
