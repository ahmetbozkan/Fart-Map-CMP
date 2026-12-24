package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.purchases.packSavingPercent
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardProgress
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedAds
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * One open unlock sheet for [target] (a fresh instance per open, see `CosmeticUnlockSheet`), per
 * `20-store/screens/unlock-sheet.md`.
 * - Buying goes through [CosmeticStore] and ads through [RewardedAds]; their progress only moves the sheet between
 *   waiting steps. [UnlockStep.Unlocked] comes from the server alone: the owned set, or a usable ad token.
 * - Purchases and ads run in [UnlocksUnderway], so they outlive the sheet and a reopened one resumes their wait.
 * - While the store or the ad is up, a server update waits: closing the sheet then would cut that flow off.
 * - While the paywall is up over the sheet, server updates wait too: it has its own thank-you, and closing the sheet
 *   would close it. What it unlocked is then used without another "It's yours.".
 * - A target already usable at open emits [UnlockSheetEvent.Unlocked] at once, without the success copy. In the Store
 *   it stays instead ([UnlockStep.Usable], `store.md` decision 3), and an item with a usable ad token shows until when
 *   it's good.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
@Suppress("LongParameterList", "TooManyFunctions") // one dependency per collaborator; one handler per action
class UnlockSheetViewModel(
    private val target: UnlockTarget,
    private val host: UnlockHost,
    private val sessions: SessionRepository,
    private val cosmetics: CosmeticRepository,
    private val unlocks: RewardedUnlockRepository,
    private val store: CosmeticStore,
    private val ads: RewardedAds,
    private val underway: UnlocksUnderway,
    private val profiles: ProfileRepository,
    private val config: RemoteConfig,
    private val offer: AllAccessOffer,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val clock: Clock,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<UnlockSheetState, UnlockSheetAction, UnlockSheetEvent>(
    UnlockSheetState(host = host, isOffline = !network.isOnline()),
) {
    private var latest: ResolvedTarget? = null
    private var priceJob: Job? = null
    private var reconnectJob: Job? = null
    private var runJob: Job? = null

    /** The starter offer has events of its own (`StarterOfferViewModel`). */
    private var shownTracked = host == UnlockHost.STARTER
    private var wasLocked = false
    private var finished = false

    /** The token list has loaded without one for this item, so one that shows up now is news. */
    private var sawNoToken = false

    /** This open found a purchase or ad already on its way, so it never offered anything. */
    private var resumed = false

    /** The ad flow just learned from the server that the limit is reached; the local list may lag behind. */
    private var serverNextAdAt: Long? = null

    /** The ad flow said ads are switched off. */
    private var adsOff = false

    private val staysAfterUnlock = host == UnlockHost.STORE || host == UnlockHost.STARTER
    private val usesAds = host != UnlockHost.PROFILE && target is UnlockTarget.Item

    init {
        viewModelScope.launch {
            sessions.session.collect { session -> setState { copy(isGuest = session.isGuest()) } }
        }
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .onEach(::resume)
                .flatMapLatest(::observeTarget)
                .collect {
                    latest = it
                    refresh()
                }
        }
        if (host == UnlockHost.STORE && target is UnlockTarget.Item) observeWorn()
        if (state.value.isOffline) awaitReconnect()
    }

    private fun observeWorn() {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest(profiles::observePublicProfile)
                .collect { profile -> setState { copy(isWorn = profile?.avatarId == target.id) } }
        }
    }

    private fun resume(uid: String) {
        if (state.value.step != UnlockStep.Loading) return
        val purchase = underway.purchaseOf(uid, target.id)
        val ad = if (usesAds) underway.adFor(uid, target.id) else null
        resumed = purchase != null || ad != null
        when {
            purchase != null -> follow(purchase, ::onPurchase)
            ad != null -> follow(ad, ::onReward)
        }
    }

    private fun <T> follow(progress: StateFlow<T>, onProgress: (T) -> Unit) {
        runJob?.cancel()
        onProgress(progress.value)
        runJob = viewModelScope.launch { progress.collect { onProgress(it) } }
    }

    private fun observeTarget(uid: String): Flow<ResolvedTarget> {
        val packs = if (target is UnlockTarget.Pack) cosmetics.observePacks() else flowOf(emptyList())
        // The sheet doesn't wait for the tokens: an unreadable list must not block buying.
        val tokens: Flow<RewardedUnlocks?> = when {
            usesAds -> unlocks.observeUnlocks(uid).map<_, RewardedUnlocks?> { it }.onStart { emit(null) }
            else -> flowOf(null)
        }
        val entitlements: Flow<Entitlements?> = when (target) {
            is UnlockTarget.Pack -> cosmetics.observeEntitlements(uid)
            is UnlockTarget.Item -> flowOf(null)
        }
        return combine(
            cosmetics.observeCatalog(),
            cosmetics.observeOwnedItemIds(uid),
            packs,
            tokens,
            entitlements,
        ) { catalog, owned, allPacks, unlocked, granted ->
            val hasAllAccess = granted?.hasAllAccess(now()) == true
            resolveTarget(target, catalog, owned, allPacks, unlocked, granted, hasAllAccess)
        }
    }

    override fun onAction(action: UnlockSheetAction) {
        when (action) {
            UnlockSheetAction.PreviewSound -> previewSound()
            is UnlockSheetAction.PreviewPackSound -> previewPackSound(action.soundId)
            UnlockSheetAction.Buy -> buy()
            UnlockSheetAction.WatchAd -> watchAd()
            UnlockSheetAction.OpenPaywall -> openPaywall()
            UnlockSheetAction.PaywallClosed -> onPaywallClosed()
            UnlockSheetAction.Restore -> restore()
            UnlockSheetAction.DeclineRestore -> declineRestore()
            UnlockSheetAction.LinkAccount -> linkAccount()
            UnlockSheetAction.WearIt -> wearIt()
            UnlockSheetAction.LogWithIt -> logWithIt()
            UnlockSheetAction.Done -> done()
        }
    }

    private fun declineRestore() {
        if (state.value.step == UnlockStep.AlreadyOwned && !state.value.isRestoring) backToOptions()
    }

    private fun done() {
        if (state.value.step is UnlockStep.Unlocked) sendEvent(UnlockSheetEvent.Unlocked(target))
    }

    private fun previewSound() {
        val preview = state.value.preview ?: return
        if (preview.itemType == CosmeticType.SOUND) sendEvent(UnlockSheetEvent.PlaySound(preview.id))
    }

    private fun previewPackSound(soundId: String) {
        val sounds = state.value.preview?.items.orEmpty().filter { it.type == CosmeticType.SOUND }
        if (sounds.any { it.id == soundId }) sendEvent(UnlockSheetEvent.PlaySound(soundId))
    }

    // What the server says.

    /** Brings the sheet in line with [latest]. Runs on every server update and whenever a purchase or ad moves on. */
    private fun refresh() {
        val resolved = latest ?: return
        if (finished || state.value.step is UnlockStep.Busy || state.value.isPaywallOpen) return
        when (resolved.status) {
            null -> if (!isWaiting()) setState { copy(step = UnlockStep.Missing, preview = null) }
            CosmeticStatus.LOCKED -> showLocked(resolved)
            // "It's yours." only for an unlock seen while locked; a free or stale target closes quietly.
            CosmeticStatus.OWNED -> if (wasLocked) finish(UnlockPath.BUY) else showUsable(resolved)
            CosmeticStatus.FREE -> showUsable(resolved)
        }
    }

    /** A purchase or ad is on its way, so the sheet must not go back to its options. */
    private fun isWaiting(): Boolean = when (state.value.step) {
        is UnlockStep.Busy, is UnlockStep.Unlocking, is UnlockStep.Late -> true
        UnlockStep.PaymentPending, UnlockStep.AlreadyOwned -> true
        UnlockStep.Restoring, UnlockStep.RestoreLate -> true
        UnlockStep.Loading, UnlockStep.Missing, UnlockStep.Choosing -> false
        UnlockStep.Usable, is UnlockStep.Unlocked -> false
    }

    /**
     * Only the Store has something to offer for it; the log sheet and the profile just use it. The starter offer opens
     * only for someone without the pack, so there it was bought before a rotation rebuilt the sheet.
     */
    private fun showUsable(resolved: ResolvedTarget) {
        when (host) {
            UnlockHost.STORE -> setState { copy(step = UnlockStep.Usable, preview = resolved.preview) }
            UnlockHost.STARTER -> {
                setState { copy(preview = resolved.preview) }
                finish(UnlockPath.BUY)
            }
            else -> finishQuietly()
        }
    }

    private fun showLocked(resolved: ResolvedTarget) {
        val step = state.value.step
        val token = resolved.item?.takeIf { usesAds }?.let { resolved.unlocks?.usableFor(it.id) }
        val adPending = step == UnlockStep.Unlocking(UnlockPath.AD) || step == UnlockStep.Late(UnlockPath.AD)
        val adToken = token.takeIf { adPending || !isWaiting() }
        if (adToken != null && host == UnlockHost.LOG) {
            if (adPending || sawNoToken) finish(UnlockPath.AD) else finishQuietly()
            return
        }
        wasLocked = true
        if (resolved.unlocks != null && token == null) sawNoToken = true
        setState {
            val next = when {
                adToken != null -> UnlockStep.Unlocked(UnlockPath.AD, adToken.until())
                isWaiting() -> step
                else -> UnlockStep.Choosing
            }
            val ad = if (adToken != null) AdOption.Hidden else adOption(resolved)
            copy(step = next, preview = resolved.preview, ad = ad)
        }
        loadPrice()
        trackShown()
    }

    private fun UnlockToken.until(): ClockTime = clockTime(expiresAtMillis, now(), zone)

    private fun adOption(resolved: ResolvedTarget): AdOption {
        val cap = config.get(RemoteConfigKeys.RewardedAdDailyCap).toInt()
        val nextAt = listOfNotNull(resolved.unlocks?.nextSlotAtMillis(cap), serverNextAdAt).maxOrNull()
        return when {
            !usesAds || !ads.isAvailable || adsOff || cap <= 0 -> AdOption.Hidden
            // Not before the tokens have loaded: there may be one already, or the limit is reached.
            resolved.item?.rewardedUnlockable != true || resolved.unlocks == null -> AdOption.Hidden
            nextAt != null && nextAt > now() -> AdOption.LimitReached(cap, clockTime(nextAt, now(), zone))
            else -> AdOption.Available
        }
    }

    /**
     * Unlocked for good. The log sheet and the profile return after a moment, except for a guest who just bought: they
     * get the "Link an account" line and "Done" (decision 4). The Store and the starter offer stay with their own buttons.
     */
    private fun finish(path: UnlockPath) {
        finished = true
        trackShown(leaving = true)
        setState { copy(step = UnlockStep.Unlocked(path), note = null) }
        val guestBought = path == UnlockPath.BUY && sessions.session.value.isGuest()
        if (staysAfterUnlock || guestBought) return
        viewModelScope.launch {
            delay(UNLOCK_RETURN_DELAY)
            sendEvent(UnlockSheetEvent.Unlocked(target))
        }
    }

    private fun finishQuietly() {
        finished = true
        sendEvent(UnlockSheetEvent.Unlocked(target))
    }

    // Price and connection.

    /** Once per open; again after a reconnect when there is still no price. */
    private fun loadPrice() {
        if (priceJob != null || state.value.isOffline) return
        priceJob = viewModelScope.launch {
            val products = (store.products() as? AppResult.Success)?.value.orEmpty()
            val option = products.firstOrNull { it.id == target.id && it.period == null }
                ?.let { BuyOption.Price(it.price) } ?: BuyOption.Unavailable
            val monthly = products.firstOrNull { it.period == PlanPeriod.MONTHLY }?.price
            val isStarter = host == UnlockHost.STARTER
            val packItems = (latest?.purchase as? PurchaseTarget.Pack)?.itemIds.orEmpty()
            setState {
                copy(
                    allAccessPrice = monthly.takeIf { offer.isOffered && !isStarter },
                    savingPercent = if (isStarter) products.packSavingPercent(target.id, packItems) else null,
                )
            }
            checkConnection()
            if (option is BuyOption.Unavailable && state.value.isOffline) {
                priceJob = null
            } else {
                setState { copy(buy = option) }
            }
            trackShown()
        }
    }

    private fun checkConnection() {
        val offline = !network.isOnline()
        setState { copy(isOffline = offline) }
        if (offline) awaitReconnect()
    }

    /** [NetworkStatus] can only be asked, so the open sheet asks every now and then, and only while it's offline. */
    private fun awaitReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            while (!network.isOnline()) delay(RECONNECT_CHECK)
            setState { copy(isOffline = false) }
            if (wasLocked && !finished) loadPrice()
        }
    }

    // Buying and restoring.

    private fun canStart(): Boolean {
        checkConnection()
        val step = state.value.step
        val open = step == UnlockStep.Choosing || (step is UnlockStep.Unlocked && step.path == UnlockPath.AD)
        return open && !finished && !state.value.isOffline
    }

    private fun buy() {
        val purchase = latest?.purchase
        val uid = activeUid()
        val offered = state.value.buy is BuyOption.Price && canStart()
        if (purchase == null || uid == null || !offered) return
        follow(underway.buy(uid, purchase), ::onPurchase)
    }

    private fun onPurchase(progress: PurchaseProgress) {
        when (progress) {
            PurchaseProgress.InStore -> moveTo(UnlockStep.Busy(UnlockPath.BUY))
            PurchaseProgress.Unlocking, PurchaseProgress.Unlocked -> moveTo(UnlockStep.Unlocking(UnlockPath.BUY))
            PurchaseProgress.Delayed -> moveTo(UnlockStep.Late(UnlockPath.BUY))
            PurchaseProgress.PaymentPending -> moveTo(UnlockStep.PaymentPending)
            PurchaseProgress.AlreadyOwned -> moveTo(UnlockStep.AlreadyOwned)
            PurchaseProgress.Cancelled -> backToOptions()
            is PurchaseProgress.Failed -> backToOptions(UnlockNote.PURCHASE_FAILED)
        }
    }

    /** Only on a tap: it takes the purchases away from the account that has them now (decision 10). */
    private fun restore() {
        val step = state.value.step
        val paid = step == UnlockStep.Late(UnlockPath.BUY)
        val offered = paid || step == UnlockStep.AlreadyOwned || step == UnlockStep.RestoreLate
        if (!offered || state.value.isRestoring) return
        setState { copy(isRestoring = true, note = null) }
        viewModelScope.launch {
            val result = store.restore()
            val category = (result as? AppResult.Failure)?.error?.category ?: "completed"
            analytics.track(AnalyticsEvent.PurchasesRestored(AnalyticsEvent.RestoreSource.UNLOCK_SHEET, category))
            setState { copy(isRestoring = false) }
            if (finished) return@launch
            if (result is AppResult.Failure) {
                setState { copy(note = UnlockNote.RESTORE_FAILED) }
                return@launch
            }
            val waiting = if (paid) UnlockStep.Unlocking(UnlockPath.BUY) else UnlockStep.Restoring
            moveTo(waiting)
            delay(RESTORE_WAIT)
            if (state.value.step == waiting) moveTo(if (paid) step else UnlockStep.RestoreLate)
        }
    }

    // All-access.

    private fun openPaywall() {
        val offered = state.value.allAccessPrice != null && state.value.step == UnlockStep.Choosing
        if (!offered || finished) return
        trackShown(leaving = true)
        setState { copy(isPaywallOpen = true, note = null) }
    }

    private fun onPaywallClosed() {
        if (!state.value.isPaywallOpen) return
        setState { copy(isPaywallOpen = false) }
        checkConnection()
        if (latest?.status == CosmeticStatus.OWNED) wasLocked = false
        // Closed while the subscription is still on its way: it covers this item, so don't offer to pay for it again.
        val subscription = activeUid()?.let(underway::paidSubscriptionOf)
        val restore = activeUid()?.let(underway::restoreOf)
        when {
            subscription != null -> follow(subscription, ::onPurchase)
            restore != null -> awaitPaywallRestore(restore)
            else -> refresh()
        }
    }

    /** The restore may bring this item, so it isn't for sale until that is known. */
    private fun awaitPaywallRestore(restore: UnlocksUnderway.Restore) {
        moveTo(UnlockStep.Restoring)
        viewModelScope.launch {
            restore.settled.join()
            if (state.value.step == UnlockStep.Restoring) backToOptions()
        }
    }

    // Ads.

    private fun watchAd() {
        val item = latest?.item
        val uid = activeUid()
        val offered = state.value.ad == AdOption.Available && state.value.step == UnlockStep.Choosing && canStart()
        if (item == null || uid == null || !offered) return
        follow(underway.watch(uid, item), ::onReward)
    }

    private fun onReward(progress: RewardProgress) {
        when (progress) {
            RewardProgress.InAd -> moveTo(UnlockStep.Busy(UnlockPath.AD))
            RewardProgress.Unlocking, RewardProgress.Unlocked -> moveTo(UnlockStep.Unlocking(UnlockPath.AD))
            RewardProgress.Delayed -> moveTo(UnlockStep.Late(UnlockPath.AD))
            is RewardProgress.CapReached -> {
                serverNextAdAt = progress.nextAtMillis
                adsOff = progress.nextAtMillis == null
                backToOptions()
            }
            RewardProgress.Dismissed -> backToOptions()
            RewardProgress.NoAd -> backToOptions(UnlockNote.NO_AD)
            RewardProgress.NotAllowed -> backToOptions(UnlockNote.ADS_NOT_ALLOWED)
            is RewardProgress.Failed -> backToOptions(UnlockNote.AD_FAILED)
        }
    }

    private fun moveTo(step: UnlockStep) {
        if (finished) return
        setState { copy(step = step, note = null) }
        refresh()
    }

    private fun backToOptions(note: UnlockNote? = null) {
        if (finished) return
        checkConnection()
        moveTo(UnlockStep.Choosing)
        if (!finished) setState { copy(note = note) }
    }

    // After the unlock.

    private fun linkAccount() {
        if (state.value.isLinking || !sessions.session.value.isGuest()) return
        setState { copy(isLinking = true, note = null) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(isLinking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) {
                    analytics.track(AnalyticsEvent.AccountLinked(AnalyticsEvent.LinkProvider.GOOGLE))
                    if (!staysAfterUnlock) sendEvent(UnlockSheetEvent.Unlocked(target))
                }
                is AppResult.Failure -> setState {
                    val conflict = result.error == AppError.Conflict
                    copy(note = if (conflict) UnlockNote.LINK_CONFLICT else UnlockNote.LINK_FAILED)
                }
            }
        }
    }

    /**
     * Never for an ad's unlock: it covers one fart, not the profile. The rules check it again. The starter offer is done
     * once its avatar is on.
     */
    private fun wearIt() {
        val uid = activeUid() ?: return
        val step = state.value.step
        val usable = step == UnlockStep.Usable || step == UnlockStep.Unlocked(UnlockPath.BUY)
        val avatarId = when (host) {
            UnlockHost.STARTER -> latest?.preview?.packAvatar?.id
            else -> latest?.item?.takeIf { it.type == CosmeticType.AVATAR }?.id
        }
        if (!usable || avatarId == null || state.value.isWorn) return
        when (profiles.updateAvatar(uid, avatarId)) {
            is AppResult.Success -> {
                analytics.track(AnalyticsEvent.CosmeticUsed(CosmeticType.AVATAR, AnalyticsEvent.CosmeticUse.WEAR))
                setState { copy(isWorn = true, note = null) }
                if (host == UnlockHost.STARTER) sendEvent(UnlockSheetEvent.Unlocked(target))
            }
            is AppResult.Failure -> setState { copy(note = UnlockNote.WEAR_FAILED) }
        }
    }

    private fun logWithIt() {
        val item = latest?.item ?: return
        val step = state.value.step
        if (step != UnlockStep.Usable && step !is UnlockStep.Unlocked) return
        analytics.track(AnalyticsEvent.CosmeticUsed(item.type, AnalyticsEvent.CosmeticUse.LOG))
        sendEvent(UnlockSheetEvent.LogWith(CosmeticPick(item.id, item.type)))
    }

    // Analytics.

    /** Once per open, when it's known what the sheet can offer, or when it closes before that ([leaving]). */
    private fun trackShown(leaving: Boolean = false) {
        val current = state.value
        val adKnown = !usesAds || latest?.unlocks != null
        val known = leaving || current.isOffline || (current.buy !is BuyOption.Loading && adKnown)
        if (shownTracked || !wasLocked || !known) return
        shownTracked = true
        analytics.track(AnalyticsEvent.CosmeticSheetShown(current.preview?.itemType, offeredOptions(current)))
    }

    private fun offeredOptions(current: UnlockSheetState): AnalyticsEvent.SheetOptions {
        val canOffer = !current.isOffline && !resumed
        val canBuy = canOffer && current.buy is BuyOption.Price
        val canWatch = canOffer && current.ad == AdOption.Available
        return when {
            canBuy && canWatch -> AnalyticsEvent.SheetOptions.BUY_AD
            canBuy -> AnalyticsEvent.SheetOptions.BUY
            canWatch -> AnalyticsEvent.SheetOptions.AD
            else -> AnalyticsEvent.SheetOptions.NONE
        }
    }

    override fun onCleared() = trackShown(leaving = true)

    private fun activeUid(): String? = (sessions.session.value as? SessionState.Active)?.uid

    private fun now(): Long = clock.now().toEpochMilliseconds()

    private fun SessionState.isGuest() = this is SessionState.Active && kind == SessionState.Kind.ANONYMOUS

    companion object {
        /** How long "It's yours." stays before the sheet returns. */
        val UNLOCK_RETURN_DELAY = 1_200.milliseconds
        internal val RECONNECT_CHECK = 2.seconds

        /** Same patience as after a purchase; the webhook usually lands within seconds. */
        internal val RESTORE_WAIT = 20.seconds
    }
}
