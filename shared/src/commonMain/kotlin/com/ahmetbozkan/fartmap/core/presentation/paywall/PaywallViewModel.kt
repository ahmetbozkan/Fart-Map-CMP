package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.allAccessPlans
import com.ahmetbozkan.fartmap.core.domain.purchases.annualSavingPercent
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.Storefront
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * One open paywall, or the status page of a subscriber (`20-store/screens/paywall.md`); a fresh instance per open.
 * - All-access is on only when the server's entitlement says so; the store's answer just moves the waiting steps.
 * - The purchase runs in [UnlocksUnderway], so it outlives the screen and a reopened one resumes the wait.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
@Suppress("LongParameterList", "TooManyFunctions") // one dependency per collaborator; one handler per action
class PaywallViewModel(
    private val source: AnalyticsEvent.PaywallSource,
    returnTo: UnlockHost,
    private val sessions: SessionRepository,
    private val cosmetics: CosmeticRepository,
    private val profiles: ProfileRepository,
    private val store: CosmeticStore,
    private val underway: UnlocksUnderway,
    private val offer: AllAccessOffer,
    private val storefront: Storefront,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
    private val clock: Clock,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<PaywallState, PaywallAction, PaywallEvent>(
    PaywallState(
        returnTo = returnTo,
        brand = storefront.brand,
        links = offer.links,
        showsMissingLinks = offer.isOffered,
        isOffline = !network.isOnline(),
    ),
) {
    private var plansJob: Job? = null
    private var reconnectJob: Job? = null
    private var runJob: Job? = null
    private var shownTracked = false

    /** The server said "off" during this open, and a purchase or restore may turn it on: then it's a thank-you. */
    private var sawOff = false
    private var expecting = false

    init {
        viewModelScope.launch {
            sessions.session.collect { setState { copy(isGuest = it.isGuest()) } }
        }
        forUser { uid -> cosmetics.observeEntitlements(uid).onEach(::onEntitlements) }
        forUser { uid ->
            profiles.observePublicProfile(uid).onEach {
                setState { copy(displayName = it?.displayName, avatarId = it?.avatarId) }
            }
        }
        viewModelScope.launch {
            cosmetics.observeCatalog().collect { catalog ->
                val paid = catalog.filter { it.type == CosmeticType.AVATAR && it.isActive && !it.isFree }
                setState { copy(avatarIds = paid.sortedBy { it.sortOrder }.map { it.id }) }
            }
        }
        resume()
        if (state.value.isOffline) awaitReconnect() else loadPlans()
    }

    /** A purchase or restore that an earlier open started goes on here. */
    private fun resume() {
        val uid = activeUid() ?: return
        val purchase = underway.subscriptionOf(uid)
        val restore = underway.restoreOf(uid)
        when {
            purchase != null -> follow(purchase)
            restore != null -> {
                expecting = true
                viewModelScope.launch { awaitRestored(restore, PaywallStep.CHOOSING) }
            }
        }
    }

    private fun forUser(observe: (uid: String) -> Flow<*>) {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest(observe)
                .collect { }
        }
    }

    override fun onAction(action: PaywallAction) {
        when (action) {
            is PaywallAction.Select -> select(action)
            PaywallAction.Subscribe -> subscribe()
            PaywallAction.Restore -> if (canRestore()) setState { copy(restoreQuestion = RestoreQuestion.TAPPED) }
            PaywallAction.ConfirmRestore -> restore()
            PaywallAction.DeclineRestore -> setState { copy(restoreQuestion = null) }
            PaywallAction.LinkAccount -> linkAccount()
            is PaywallAction.OpenPage -> openPage(action.page)
            PaywallAction.PageNotOpened -> onPageNotOpened()
            PaywallAction.Closed -> trackDismissed()
        }
    }

    // What the server says.

    private fun onEntitlements(entitlements: Entitlements) {
        val isOn = entitlements.hasAllAccess(clock.now().toEpochMilliseconds())
        if (!isOn) sawOff = true
        val step = state.value.step
        val next = when {
            isOn && (step == PaywallStep.SUBSCRIBED || (sawOff && expecting)) -> PaywallStep.SUBSCRIBED
            isOn -> PaywallStep.ACTIVE
            step == PaywallStep.LOADING || step.isOn() -> PaywallStep.CHOOSING
            else -> step
        }
        setState {
            copy(
                step = next,
                boughtCount = entitlements.itemIds.size,
                paidUntil = entitlements.allAccessUntilMillis?.takeIf { isOn }?.toDate(),
                note = note.takeIf { next == step },
                restoreQuestion = restoreQuestion.takeIf { next == step },
            )
        }
        trackShown()
    }

    private fun Long.toDate() = Instant.fromEpochMilliseconds(this).toLocalDateTime(zone).date

    // Plans and connection.

    /** Once per open; again after a reconnect when there are still no prices. */
    private fun loadPlans() {
        if (plansJob != null) return
        plansJob = viewModelScope.launch {
            val products = (store.products() as? AppResult.Success)?.value.orEmpty()
            // Without the legal pages nothing may be sold, however the screen was reached (decision 5).
            val plans = products.allAccessPlans().takeIf { offer.isOffered }.orEmpty()
            checkConnection()
            if (plans.isEmpty() && state.value.isOffline) {
                plansJob = null
                return@launch
            }
            setState {
                val first = plans.firstOrNull()?.period
                copy(
                    plans = when (first) {
                        null -> PlansState.Unavailable
                        else -> PlansState.Ready(plans, plans.annualSavingPercent())
                    },
                    selected = first ?: selected,
                )
            }
        }
    }

    private fun checkConnection() {
        val offline = !network.isOnline()
        setState { copy(isOffline = offline) }
        if (offline) awaitReconnect()
    }

    /** [NetworkStatus] can only be asked, so the open screen asks every now and then, and only while it's offline. */
    private fun awaitReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            while (!network.isOnline()) delay(RECONNECT_CHECK)
            setState { copy(isOffline = false) }
            loadPlans()
        }
    }

    // Subscribing.

    private fun select(action: PaywallAction.Select) {
        val isSold = (state.value.plans as? PlansState.Ready)?.plans.orEmpty().any { it.period == action.period }
        if (state.value.step == PaywallStep.CHOOSING && isSold) setState { copy(selected = action.period) }
    }

    private fun subscribe() {
        checkConnection()
        val current = state.value
        val plan = current.selectedPlan
        val uid = activeUid()
        val open = current.step == PaywallStep.CHOOSING && !current.isOffline && !current.isRestoring
        if (!open || plan == null || uid == null) return
        follow(underway.buy(uid, PurchaseTarget.AllAccess(plan.id, current.selected)))
    }

    private fun follow(progress: StateFlow<PurchaseProgress>) {
        runJob?.cancel()
        expecting = true
        onPurchase(progress.value)
        runJob = viewModelScope.launch { progress.collect(::onPurchase) }
    }

    private fun onPurchase(progress: PurchaseProgress) {
        when (progress) {
            PurchaseProgress.InStore -> moveTo(PaywallStep.IN_STORE)
            PurchaseProgress.Unlocking, PurchaseProgress.Restoring, PurchaseProgress.Unlocked ->
                moveTo(PaywallStep.UNLOCKING)
            PurchaseProgress.Delayed -> moveTo(PaywallStep.LATE)
            PurchaseProgress.PaymentPending -> moveTo(PaywallStep.PAYMENT_PENDING)
            PurchaseProgress.AlreadyOwned -> {
                moveTo(PaywallStep.CHOOSING)
                if (!state.value.step.isOn()) {
                    setState { copy(restoreQuestion = RestoreQuestion.ALREADY_SUBSCRIBED) }
                }
            }
            PurchaseProgress.Cancelled -> {
                expecting = false
                moveTo(PaywallStep.CHOOSING)
            }
            // Still expecting: the store can report an error after taking the payment.
            is PurchaseProgress.Failed -> moveTo(PaywallStep.CHOOSING, PaywallNote.PURCHASE_FAILED)
        }
    }

    /** Never away from what the server already confirmed. */
    private fun moveTo(step: PaywallStep, note: PaywallNote? = null) {
        if (!state.value.step.isOn()) setState { copy(step = step, note = note) }
        trackShown()
    }

    private fun PaywallStep.isOn() = this == PaywallStep.SUBSCRIBED || this == PaywallStep.ACTIVE

    // Restoring.

    private fun canRestore(): Boolean = !state.value.isRestoring && when (state.value.step) {
        PaywallStep.CHOOSING, PaywallStep.LATE, PaywallStep.PAYMENT_PENDING, PaywallStep.ACTIVE -> true
        PaywallStep.LOADING, PaywallStep.IN_STORE, PaywallStep.UNLOCKING -> false
        PaywallStep.RESTORING, PaywallStep.SUBSCRIBED -> false
    }

    /** Only after the question: it takes the purchases away from the account that has them now (decision 12). */
    private fun restore() {
        val uid = activeUid()
        if (state.value.restoreQuestion == null || !canRestore() || uid == null) return
        val before = state.value.step
        // Before the call: the server can be faster than the store's answer.
        expecting = true
        setState { copy(restoreQuestion = null, isRestoring = true, note = null) }
        val restore = underway.restore(uid) {
            val category = (it as? AppResult.Failure)?.error?.category ?: "completed"
            analytics.track(AnalyticsEvent.PurchasesRestored(AnalyticsEvent.RestoreSource.PAYWALL, category))
        }
        viewModelScope.launch {
            val result = restore.result.await()
            setState { copy(isRestoring = false) }
            when {
                result is AppResult.Failure -> setState { copy(note = PaywallNote.RESTORE_FAILED) }
                state.value.step == PaywallStep.ACTIVE -> setState { copy(note = PaywallNote.RESTORED) }
                state.value.step != PaywallStep.SUBSCRIBED -> awaitRestored(restore, before)
            }
        }
    }

    private suspend fun awaitRestored(restore: UnlocksUnderway.Restore, before: PaywallStep) {
        val waiting = if (before == PaywallStep.LATE) PaywallStep.UNLOCKING else PaywallStep.RESTORING
        moveTo(waiting)
        restore.settled.join()
        if (state.value.step == waiting) moveTo(before, PaywallNote.RESTORED_WITHOUT_ALL_ACCESS)
    }

    // The guest's link, and pages.

    private fun linkAccount() {
        if (state.value.isLinking || !sessions.session.value.isGuest()) return
        setState { copy(isLinking = true, note = null) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(isLinking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) {
                    analytics.track(AnalyticsEvent.AccountLinked(AnalyticsEvent.LinkProvider.GOOGLE))
                }
                is AppResult.Failure -> setState {
                    val conflict = result.error == AppError.Conflict
                    copy(note = if (conflict) PaywallNote.LINK_CONFLICT else PaywallNote.LINK_FAILED)
                }
            }
        }
    }

    private fun openPage(page: PaywallPage) {
        val url = when (page) {
            PaywallPage.TERMS -> offer.links.termsUrl
            PaywallPage.PRIVACY -> offer.links.privacyUrl
            PaywallPage.SUBSCRIPTIONS -> storefront.subscriptionsUrl
        }
        if (url != null) sendEvent(PaywallEvent.OpenUrl(url))
    }

    private fun onPageNotOpened() {
        logger.warn(feature = "paywall", operation = "open_page", event = "page_not_opened", error = AppError.Unknown)
        setState { copy(note = PaywallNote.PAGE_FAILED) }
    }

    // Analytics.

    /** Once per open, and only for the offer: not for a subscriber's status page or a purchase still on its way. */
    private fun trackShown() {
        if (shownTracked || state.value.step != PaywallStep.CHOOSING) return
        shownTracked = true
        analytics.track(AnalyticsEvent.PaywallShown(source))
    }

    /** A paid subscription that is still on its way isn't a dismissal. */
    private fun trackDismissed() {
        val unpaid = when (state.value.step) {
            PaywallStep.CHOOSING, PaywallStep.IN_STORE, PaywallStep.RESTORING -> true
            else -> false
        }
        if (shownTracked && unpaid) analytics.track(AnalyticsEvent.PaywallDismissed(source))
    }

    private fun activeUid(): String? = (sessions.session.value as? SessionState.Active)?.uid

    private fun SessionState.isGuest() = this is SessionState.Active && kind == SessionState.Kind.ANONYMOUS

    internal companion object {
        val RECONNECT_CHECK = 2.seconds
    }
}
