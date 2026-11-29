package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.packStatus
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * One open unlock sheet for [target] (a fresh instance per open, see `CosmeticUnlockSheet`).
 * - Resolves the target from the catalog, the packs (pack targets only) and the owned set, with [cosmeticStatus] /
 *   [packStatus]: the same rule as the pickers and the Wardrobe.
 * - A target already usable at open (a stale locked chip) emits [UnlockSheetEvent.Unlocked] at once, without the
 *   success copy. A locked target shows READY (or OFFLINE) and tracks `cosmetic_sheet_shown` once.
 * - Only the server mirror unlocks: when the owned set comes to contain the item (every pack item) while the sheet
 *   shows it locked, the phase turns UNLOCKED ("It's yours.") and [UnlockSheetEvent.Unlocked] follows after
 *   [UNLOCK_RETURN_DELAY]. Nothing here writes or grants anything.
 * - Buy and Watch Ad arrive with STORY-01-06-03/-04; until then the sheet offers no unlock path (`options = none`).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class UnlockSheetViewModel(
    private val target: UnlockTarget,
    private val sessions: SessionRepository,
    private val cosmetics: CosmeticRepository,
    network: NetworkStatus,
    private val analytics: AnalyticsTracker,
) : StateViewModel<UnlockSheetState, UnlockSheetAction, UnlockSheetEvent>(UnlockSheetState()) {

    private val offlineAtOpen = !network.isOnline()
    private var shownTracked = false
    private var wasLocked = false
    private var finished = false

    init {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .filterNotNull()
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    val packs = if (target is UnlockTarget.Pack) cosmetics.observePacks() else flowOf(emptyList())
                    combine(cosmetics.observeCatalog(), cosmetics.observeOwnedItemIds(uid), packs, ::resolve)
                }
                .collect(::onResolved)
        }
    }

    override fun onAction(action: UnlockSheetAction) {
        when (action) {
            UnlockSheetAction.PreviewSound -> previewSound()
        }
    }

    private fun previewSound() {
        val soundId = state.value.preview?.soundId ?: return
        sendEvent(UnlockSheetEvent.PlaySound(soundId))
    }

    /** A null status means missing (unknown, or retired and not owned). */
    private data class Resolved(val preview: UnlockPreview?, val status: CosmeticStatus?)

    private fun resolve(catalog: List<CosmeticItem>, owned: Set<String>, packs: List<CosmeticPack>): Resolved =
        when (target) {
            is UnlockTarget.Item -> resolveItem(catalog.firstOrNull { it.id == target.id }, owned)
            is UnlockTarget.Pack -> resolvePack(packs.firstOrNull { it.id == target.id }, catalog, owned)
        }

    private fun resolveItem(item: CosmeticItem?, owned: Set<String>): Resolved {
        val status = item?.let { cosmeticStatus(it, owned) } ?: return Resolved(null, null)
        val preview = UnlockPreview(
            itemType = item.type,
            name = item.name,
            description = item.description,
            soundId = item.id.takeIf { item.type == CosmeticType.SOUND },
        )
        return Resolved(preview, status)
    }

    private fun resolvePack(pack: CosmeticPack?, catalog: List<CosmeticItem>, owned: Set<String>): Resolved {
        val status = pack?.let { packStatus(it, owned) }
        if (pack == null || (!pack.isActive && status != CosmeticStatus.OWNED)) return Resolved(null, null)
        val names = catalog.associate { it.id to it.name }
        val preview = UnlockPreview(
            itemType = null,
            name = pack.name,
            description = pack.description,
            itemNames = pack.itemIds.mapNotNull { names[it] },
        )
        return Resolved(preview, status)
    }

    private fun onResolved(resolved: Resolved) {
        if (finished) return
        when (resolved.status) {
            null -> setState { copy(phase = UnlockPhase.MISSING, preview = null) }
            CosmeticStatus.LOCKED -> showLocked(resolved.preview)
            // "It's yours." only for a purchase-style unlock seen while locked; a free or stale target closes quietly.
            CosmeticStatus.OWNED -> finish(successCopy = wasLocked)
            CosmeticStatus.FREE -> finish(successCopy = false)
        }
    }

    private fun showLocked(preview: UnlockPreview?) {
        wasLocked = true
        setState { copy(phase = if (offlineAtOpen) UnlockPhase.OFFLINE else UnlockPhase.READY, preview = preview) }
        if (!shownTracked) {
            shownTracked = true
            analytics.track(AnalyticsEvent.CosmeticSheetShown(preview?.itemType, AnalyticsEvent.SheetOptions.NONE))
        }
    }

    private fun finish(successCopy: Boolean) {
        finished = true
        if (!successCopy) {
            sendEvent(UnlockSheetEvent.Unlocked(target))
            return
        }
        setState { copy(phase = UnlockPhase.UNLOCKED) }
        viewModelScope.launch {
            delay(UNLOCK_RETURN_DELAY)
            sendEvent(UnlockSheetEvent.Unlocked(target))
        }
    }

    companion object {
        /** How long "It's yours." stays before the sheet returns. */
        val UNLOCK_RETURN_DELAY = 1_200.milliseconds
    }
}
