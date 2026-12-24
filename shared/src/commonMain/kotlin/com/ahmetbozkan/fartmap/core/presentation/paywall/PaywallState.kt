package com.ahmetbozkan.fartmap.core.presentation.paywall

import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.StoreProduct
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.platform.StoreBrand
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import kotlinx.datetime.LocalDate

/** Where the paywall stands. Only the server's entitlement leads to [SUBSCRIBED] and [ACTIVE]. */
enum class PaywallStep {
    /** The entitlements haven't arrived yet. */
    LOADING,
    CHOOSING,

    /** The store's sheet is up (or about to be). */
    IN_STORE,

    /** Paid; waiting for the server. */
    UNLOCKING,

    /** Paid, and the server is late. It still opens by itself; never offer to pay again. */
    LATE,
    PAYMENT_PENDING,

    /** Restored; waiting for the server. Nothing was charged, so nothing here says "paid". */
    RESTORING,

    /** All-access came on during this open: the thank-you. */
    SUBSCRIBED,

    /** All-access was on already: the status page. */
    ACTIVE,
}

/** What is on sale. The prices are the store's own text. */
sealed interface PlansState {
    data object Loading : PlansState

    /** [savingPercent] is what annual saves against twelve months; null hides it. */
    data class Ready(val plans: List<StoreProduct>, val savingPercent: Int?) : PlansState

    data object Unavailable : PlansState
}

/** Why the restore question is up; it always warns that restoring moves purchases (decision 12). */
enum class RestoreQuestion { TAPPED, ALREADY_SUBSCRIBED }

/** One short line about what just happened. */
enum class PaywallNote {
    PURCHASE_FAILED,
    RESTORED,
    RESTORED_WITHOUT_ALL_ACCESS,
    RESTORE_FAILED,
    LINK_FAILED,
    LINK_CONFLICT,
    PAGE_FAILED,
}

/** The all-access paywall and status page (`20-store/screens/paywall.md`). [returnTo] is where its button leads back. */
data class PaywallState(
    val returnTo: UnlockHost,
    val brand: StoreBrand,
    val links: LegalLinks,
    /** Marks a page without an address, for testers; prod never sells without both. */
    val showsMissingLinks: Boolean = false,
    val step: PaywallStep = PaywallStep.LOADING,
    val plans: PlansState = PlansState.Loading,
    val selected: PlanPeriod = PlanPeriod.ANNUAL,
    /** Paid avatars of the catalog, to show off. */
    val avatarIds: List<String> = emptyList(),
    val boughtCount: Int = 0,
    val paidUntil: LocalDate? = null,
    val displayName: String? = null,
    val avatarId: String? = null,
    val restoreQuestion: RestoreQuestion? = null,
    val note: PaywallNote? = null,
    val isOffline: Boolean = false,
    val isGuest: Boolean = false,
    val isRestoring: Boolean = false,
    val isLinking: Boolean = false,
) {
    val selectedPlan: StoreProduct? get() = (plans as? PlansState.Ready)?.plans?.firstOrNull { it.period == selected }
}

enum class PaywallPage { TERMS, PRIVACY, SUBSCRIPTIONS }

sealed interface PaywallAction {
    data class Select(val period: PlanPeriod) : PaywallAction
    data object Subscribe : PaywallAction

    /** Asks first; [ConfirmRestore] runs it. */
    data object Restore : PaywallAction
    data object ConfirmRestore : PaywallAction
    data object DeclineRestore : PaywallAction
    data object LinkAccount : PaywallAction
    data class OpenPage(val page: PaywallPage) : PaywallAction

    /** The device has nothing to open the page with. */
    data object PageNotOpened : PaywallAction

    /** The user closed the screen, any way. */
    data object Closed : PaywallAction
}

sealed interface PaywallEvent {
    data class OpenUrl(val url: String) : PaywallEvent
}
