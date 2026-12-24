package com.ahmetbozkan.fartmap.feature.store.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.nullUntilFirst
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfOrder
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfSources
import com.ahmetbozkan.fartmap.feature.store.domain.shelfItems
import com.ahmetbozkan.fartmap.feature.store.domain.shelfPacks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * Browsing the Store. Labels come from the shared status rules, so the Store, the pickers and the sheets agree.
 * Nothing is bought, worn or granted here: a tap opens the item's sheet.
 *
 * The tab keeps this ViewModel while other tabs show, so a visit runs from [StoreAction.Opened] to
 * [StoreAction.Closed]: each one counts once, sorts the shelf afresh and asks the store for prices again.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
@Suppress("LongParameterList") // one dependency per collaborator
class StoreViewModel(
    private val sessions: SessionRepository,
    private val cosmetics: CosmeticRepository,
    private val unlocks: RewardedUnlockRepository,
    private val profiles: ProfileRepository,
    private val store: CosmeticStore,
    offer: AllAccessOffer,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val clock: Clock,
) : StateViewModel<StoreState, StoreAction, StoreEvent>(
    StoreState(isOffline = !network.isOnline(), offersAllAccess = offer.isOffered),
) {
    private val order = ShelfOrder()
    private var latest: Snapshot? = null
    private var isOpen = false

    /** There is a screen to open a sheet on: unlike [isOpen], not during [CLOSE_GRACE]. */
    private var hasScreen = false
    private var closeJob: Job? = null
    private var connectionJob: Job? = null
    private var priceJob: Job? = null

    /** The item to open as soon as the shelf is there; dropped with the visit, so no later one opens a sheet by itself. */
    private var pendingItemId: String? = null

    init {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest(::observe)
                .collect {
                    latest = it
                    show()
                }
        }
    }

    /** Null: not arrived yet. */
    private data class Snapshot(
        val catalog: List<CosmeticItem>?,
        val owned: Set<String>?,
        val packs: List<CosmeticPack>?,
        val entitlements: Entitlements?,
        val extras: Extras,
    )

    /** What only decorates the shelf, so it never holds it up. */
    private data class Extras(val unlocks: RewardedUnlocks = RewardedUnlocks(), val wornAvatarId: String? = null)

    private fun observe(uid: String): Flow<Snapshot> {
        val extras = combine(
            unlocks.observeUnlocks(uid).onStart { emit(RewardedUnlocks()) },
            profiles.observePublicProfile(uid).map { it?.avatarId }.onStart { emit(null) },
            ::Extras,
        )
        return combine(
            cosmetics.observeCatalog().nullUntilFirst(),
            cosmetics.observeOwnedItemIds(uid).nullUntilFirst(),
            cosmetics.observePacks().nullUntilFirst(),
            cosmetics.observeEntitlements(uid).nullUntilFirst(),
            extras,
            ::Snapshot,
        )
    }

    private fun show() {
        val snapshot = latest ?: return
        val catalog = snapshot.catalog
        val owned = snapshot.owned
        val entitlements = snapshot.entitlements
        if (catalog == null || owned == null || entitlements == null) {
            setState { copy(isLoading = true) }
            return
        }
        val sources = ShelfSources(
            catalog = catalog,
            owned = owned,
            entitlements = entitlements,
            hasAllAccess = entitlements.hasAllAccess(clock.now().toEpochMilliseconds()),
            unlocks = snapshot.extras.unlocks,
            wornAvatarId = snapshot.extras.wornAvatarId,
        )
        val avatars = order.items(shelfItems(sources, CosmeticType.AVATAR))
        val sounds = order.items(shelfItems(sources, CosmeticType.SOUND))
        val packs = snapshot.packs?.let { order.packs(shelfPacks(it, sources)) }
        setState {
            copy(
                isLoading = false,
                hasAllAccess = sources.hasAllAccess,
                avatars = avatars,
                sounds = sounds,
                packs = packs,
            )
        }
        openPending()
    }

    override fun onAction(action: StoreAction) {
        when (action) {
            StoreAction.Opened -> onOpened()
            StoreAction.Closed -> onClosed()
            StoreAction.Shown -> watchConnection()
            StoreAction.Hidden -> connectionJob?.cancel()
            is StoreAction.Tapped -> sendEvent(StoreEvent.OpenSheet(action.target))
            is StoreAction.Hear -> sendEvent(StoreEvent.PlaySound(action.soundId))
            is StoreAction.OpenAt -> {
                pendingItemId = action.itemId
                openPending()
            }
        }
    }

    private fun openPending() {
        val id = pendingItemId ?: return
        if (state.value.isLoading || !hasScreen) return
        pendingItemId = null
        sendEvent(StoreEvent.OpenSheet(UnlockTarget.Item(id), scrollTo = true))
    }

    // One visit.

    private fun onOpened() {
        closeJob?.cancel()
        hasScreen = true
        if (isOpen) {
            openPending()
            return
        }
        isOpen = true
        analytics.track(AnalyticsEvent.WardrobeOpened)
        order.reset()
        show()
        setState { copy(isOffline = !network.isOnline()) }
        if (!state.value.isOffline) loadPrices()
    }

    private fun onClosed() {
        hasScreen = false
        closeJob?.cancel()
        closeJob = viewModelScope.launch {
            delay(CLOSE_GRACE)
            isOpen = false
            pendingItemId = null
        }
    }

    /** [NetworkStatus] can only be asked, so the Store asks every now and then, on screen only. Prices return with the connection. */
    private fun watchConnection() {
        connectionJob?.cancel()
        connectionJob = viewModelScope.launch {
            while (true) {
                val offline = !network.isOnline()
                val isBack = state.value.isOffline && !offline
                setState { copy(isOffline = offline) }
                if (isBack) loadPrices()
                delay(CONNECTION_CHECK)
            }
        }
    }

    /** Known prices stay up while they're asked for again, and when the store doesn't answer this time. */
    private fun loadPrices() {
        priceJob?.cancel()
        setState { copy(prices = prices?.ifEmpty { null }) }
        priceJob = viewModelScope.launch {
            val answer = (store.products() as? AppResult.Success)?.value
                ?.filter { it.period == null }
                ?.associate { it.id to it.price }
            setState { copy(prices = answer ?: prices.orEmpty()) }
        }
    }

    internal companion object {
        /** A rotation closes and opens the screen at once; that isn't a new visit. */
        val CLOSE_GRACE = 1.seconds
        val CONNECTION_CHECK = 2.seconds
    }
}
