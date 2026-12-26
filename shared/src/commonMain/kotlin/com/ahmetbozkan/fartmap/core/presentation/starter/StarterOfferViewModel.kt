package com.ahmetbozkan.fartmap.core.presentation.starter

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.RemoteConfig
import com.ahmetbozkan.fartmap.core.platform.RemoteConfigKeys
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * [offered] is the pack whose sheet is up; null while there is none. [isPassed]: the map has settled and there is
 * nothing to offer right now, so something else may use the calm moment (`09-first-run/screens/first-map.md`).
 */
data class StarterOfferState(val offered: UnlockTarget.Pack? = null, val isPassed: Boolean = false)

sealed interface StarterOfferAction {
    /** The Map tab is in front of the user with nothing open on it, or no longer is. */
    data class CalmChanged(val isCalm: Boolean) : StarterOfferAction

    /** The map was touched or moved: the offer waits until it rests again. */
    data object MapMoved : StarterOfferAction

    /** The sheet closed; [unlocked] when the pack is the user's now. */
    data class Closed(val unlocked: Boolean) : StarterOfferAction
}

sealed interface StarterOfferEvent

/**
 * When the one-time starter pack sheet may slide up (`20-store/screens/starter-pack.md`); the sheet itself is the unlock
 * sheet with `UnlockHost.STARTER`.
 *
 * It waits for the map to be calm for [SETTLE], also in a later session, and then checks everything again: the switch in
 * Remote Config, a first log that showed its card, an adult, no all-access, none of the pack's items owned or being
 * bought, a connection and a store price. The one chance is spent only when all of that holds and the map is still calm.
 */
@OptIn(ExperimentalTime::class)
@Suppress("LongParameterList") // one collaborator per condition
class StarterOfferViewModel(
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val cosmetics: CosmeticRepository,
    private val store: CosmeticStore,
    private val underway: UnlocksUnderway,
    private val config: RemoteConfig,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val clock: Clock,
) : StateViewModel<StarterOfferState, StarterOfferAction, StarterOfferEvent>(StarterOfferState()) {
    private var isCalm = false
    private var checkJob: Job? = null

    /** Whose chance is spent although the map got busy in that very moment: it still shows at the next calm one. */
    private var spentUnseenBy: String? = null

    init {
        // The offer belongs to one user: a sign-out or switch takes it down.
        viewModelScope.launch {
            sessions.session.map { (it as? SessionState.Active)?.uid }.distinctUntilChanged().drop(1).collect {
                setState { copy(offered = null) }
                check()
            }
        }
    }

    override fun onAction(action: StarterOfferAction) {
        when (action) {
            is StarterOfferAction.CalmChanged -> {
                isCalm = action.isCalm
                check()
            }
            StarterOfferAction.MapMoved -> check()
            is StarterOfferAction.Closed -> onClosed(action.unlocked)
        }
    }

    private fun check() {
        checkJob?.cancel()
        if (state.value.isPassed) setState { copy(isPassed = false) }
        if (!isCalm || state.value.offered != null) return
        checkJob = viewModelScope.launch {
            delay(SETTLE)
            offerIfDue()
            currentCoroutineContext().ensureActive()
            if (state.value.offered == null) setState { copy(isPassed = true) }
        }
    }

    private suspend fun offerIfDue() {
        val isOn = config.get(RemoteConfigKeys.StarterPackOfferEnabled)
        if (!isOn || (spentUnseenBy == null && !preferences.isStarterPackOfferDue())) return
        // An unknown age band waits here until it's known.
        val user = sessions.session.filterIsInstance<SessionState.Active>().first { it.ageBand != AgeBand.UNKNOWN }
        val uid = user.uid
        val mayOffer = user.ageBand == AgeBand.ADULT && isForSale() && isWanted(uid)
        if (!mayOffer || !spendChance(uid)) return
        currentCoroutineContext().ensureActive()
        spentUnseenBy = null
        setState { copy(offered = UnlockTarget.Pack(PACK_ID)) }
        analytics.track(AnalyticsEvent.StarterOfferShown)
    }

    /** Never for a subscriber, nor for someone who has (or is just buying) one of the items: they'd pay twice. */
    private suspend fun isWanted(uid: String): Boolean {
        val pack = starterPack()
        // Asked of the server: a failed read must not pass for "owns nothing".
        val owned = (cosmetics.currentEntitlements(uid) as? AppResult.Success)?.value
        if (pack == null || owned == null) return false
        val subscribes = owned.hasAllAccess(clock.now().toEpochMilliseconds()) || underway.subscriptionOf(uid) != null
        val hasSome = pack.itemIds.any { it in owned.itemIds }
        val isBuying = (pack.itemIds + pack.id).any { underway.purchaseOf(uid, it) != null }
        return !subscribes && !hasSome && !isBuying && underway.restoreOf(uid) == null
    }

    private suspend fun starterPack(): CosmeticPack? {
        val pack = cosmetics.observePacks().first().firstOrNull { it.id == PACK_ID && it.isActive } ?: return null
        val known = cosmetics.observeCatalog().first().filter { it.isActive }.map { it.id }
        return pack.takeIf { it.itemIds.isNotEmpty() && known.containsAll(it.itemIds) }
    }

    private suspend fun isForSale(): Boolean {
        if (!network.isOnline()) return false
        val products = (store.products() as? AppResult.Success)?.value.orEmpty()
        return products.any { it.id == PACK_ID && it.period == null }
    }

    private suspend fun spendChance(uid: String): Boolean {
        if (spentUnseenBy == uid) return true
        return withContext(NonCancellable) {
            preferences.consumeStarterPackOffer().also { if (it) spentUnseenBy = uid }
        }
    }

    private fun onClosed(unlocked: Boolean) {
        if (state.value.offered == null) return
        val result = if (unlocked || isPaid()) {
            AnalyticsEvent.OfferResult.BOUGHT
        } else {
            AnalyticsEvent.OfferResult.DISMISSED
        }
        setState { copy(offered = null) }
        analytics.track(AnalyticsEvent.StarterOfferResult(result))
    }

    /** Closed while the server was still unlocking it: paid is bought. */
    private fun isPaid(): Boolean {
        val uid = (sessions.session.value as? SessionState.Active)?.uid ?: return false
        val progress = underway.purchaseOf(uid, PACK_ID)?.value
        return progress == PurchaseProgress.Unlocking || progress == PurchaseProgress.Delayed
    }

    companion object {
        const val PACK_ID = "pack_starter"

        /** How long the map must rest: long enough for a card that just closed to lead somewhere. */
        val SETTLE = 1.seconds
    }
}
