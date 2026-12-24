package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import kotlinx.datetime.LocalDate

private val annual = StoreProduct("all_access:annual", "$14.99", PlanPeriod.ANNUAL)
private val monthly = StoreProduct("all_access:monthly", "$1.99", PlanPeriod.MONTHLY)

@Suppress("MagicNumber") // a sample date
private val paidUntil = LocalDate(2027, 3, 14)

private val ready = PaywallState(
    returnTo = UnlockHost.LOG,
    brand = StoreBrand.GOOGLE_PLAY,
    links = LegalLinks(termsUrl = "https://example.com/terms", privacyUrl = "https://example.com/privacy"),
    step = PaywallStep.CHOOSING,
    plans = PlansState.Ready(listOf(annual, monthly), savingPercent = 37),
    avatarIds = listOf("avatar_free_bean", "avatar_free_cloud", "avatar_backdraft_dragon"),
    displayName = "Gassy Gary",
    avatarId = "avatar_free_bean",
)

@Composable
private fun Page(state: PaywallState) = FartMapTheme { Surface { PaywallScreen(state, onAction = {}, onClose = {}) } }

@Preview
@Composable
private fun AnnualSelectedPreview() = Page(ready)

@Preview
@Composable
private fun MonthlySelectedBoughtItemsPreview() = Page(ready.copy(selected = PlanPeriod.MONTHLY, boughtCount = 3))

@Preview
@Composable
private fun LoadingPreview() = Page(ready.copy(step = PaywallStep.LOADING, plans = PlansState.Loading))

@Preview
@Composable
private fun OnePlanPreview() =
    Page(ready.copy(plans = PlansState.Ready(listOf(monthly), null), selected = PlanPeriod.MONTHLY))

@Preview
@Composable
private fun NoPricesPreview() = Page(ready.copy(plans = PlansState.Unavailable))

@Preview
@Composable
private fun OfflinePreview() = Page(ready.copy(isOffline = true))

@Preview
@Composable
private fun InStorePreview() = Page(ready.copy(step = PaywallStep.IN_STORE))

@Preview
@Composable
private fun UnlockingPreview() = Page(ready.copy(step = PaywallStep.UNLOCKING))

@Preview
@Composable
private fun LatePreview() = Page(ready.copy(step = PaywallStep.LATE))

@Preview
@Composable
private fun PaymentPendingPreview() = Page(ready.copy(step = PaywallStep.PAYMENT_PENDING))

@Preview
@Composable
private fun FailedPreview() = Page(ready.copy(note = PaywallNote.PURCHASE_FAILED))

@Preview
@Composable
private fun RestoreQuestionPreview() = Page(ready.copy(restoreQuestion = RestoreQuestion.TAPPED))

@Preview
@Composable
private fun DevWithoutLegalPagesPreview() =
    Page(ready.copy(links = LegalLinks(null, null), showsMissingLinks = true))

@Preview
@Composable
private fun SubscribedPreview() = Page(ready.copy(step = PaywallStep.SUBSCRIBED))

@Preview
@Composable
private fun SubscribedGuestPreview() =
    Page(ready.copy(step = PaywallStep.SUBSCRIBED, isGuest = true, returnTo = UnlockHost.STORE))

@Preview
@Composable
private fun StatusPreview() = Page(ready.copy(step = PaywallStep.ACTIVE, paidUntil = paidUntil))
