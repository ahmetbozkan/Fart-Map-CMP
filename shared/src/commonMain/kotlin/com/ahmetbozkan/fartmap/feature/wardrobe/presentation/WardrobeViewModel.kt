package com.ahmetbozkan.fartmap.feature.wardrobe.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.wardrobeEntries
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.wardrobePacks
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * Browse + unlock (STORY-01-06-02). Statuses come from the shared rule, so the Wardrobe, the pickers and the unlock
 * sheet agree. Nothing is equipped or granted here: a locked tap opens the sheet, which waits for the server mirror.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WardrobeViewModel(
    private val sessions: SessionRepository,
    private val cosmetics: CosmeticRepository,
    network: NetworkStatus,
    analytics: AnalyticsTracker,
) : StateViewModel<WardrobeState, WardrobeAction, WardrobeEvent>(WardrobeState(offline = !network.isOnline())) {

    init {
        analytics.track(AnalyticsEvent.WardrobeOpened)
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    combine(
                        cosmetics.observeCatalog().nullUntilFirst(),
                        cosmetics.observeOwnedItemIds(uid).nullUntilFirst(),
                        cosmetics.observePacks().nullUntilFirst(),
                        ::Snapshot,
                    )
                }
                .collect(::show)
        }
    }

    /** Null catalog, owned set or packs: not arrived yet. */
    private data class Snapshot(
        val catalog: List<CosmeticItem>?,
        val owned: Set<String>?,
        val packs: List<CosmeticPack>?,
    )

    private fun <T : Any> Flow<T>.nullUntilFirst(): Flow<T?> = map<T, T?> { it }.onStart { emit(null) }

    private fun show(snapshot: Snapshot) {
        val catalog = snapshot.catalog
        val owned = snapshot.owned
        setState {
            if (catalog == null || owned == null) {
                copy(loading = true)
            } else {
                copy(
                    loading = false,
                    avatars = wardrobeEntries(catalog, owned, CosmeticType.AVATAR),
                    sounds = wardrobeEntries(catalog, owned, CosmeticType.SOUND),
                    packsLoaded = snapshot.packs != null,
                    packs = wardrobePacks(snapshot.packs.orEmpty(), catalog, owned),
                )
            }
        }
    }

    override fun onAction(action: WardrobeAction) {
        when (action) {
            is WardrobeAction.EntryTapped -> onEntryTapped(action.target)
            is WardrobeAction.PreviewSound -> sendEvent(WardrobeEvent.PlaySound(action.soundId))
            WardrobeAction.Back -> sendEvent(WardrobeEvent.Close)
        }
    }

    private fun onEntryTapped(target: UnlockTarget) {
        if (isLocked(target)) sendEvent(WardrobeEvent.OpenUnlock(target))
    }

    private fun isLocked(target: UnlockTarget): Boolean {
        val current = state.value
        val status = when (target) {
            is UnlockTarget.Item -> (current.avatars + current.sounds).firstOrNull { it.item.id == target.id }?.status
            is UnlockTarget.Pack -> current.packs.firstOrNull { it.pack.id == target.id }?.status
        }
        return status == CosmeticStatus.LOCKED
    }
}
