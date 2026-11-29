package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget

/**
 * Where the unlock sheet stands (`CosmeticUnlockSheet.md`, shell of STORY-01-06-02).
 * - [LOADING]: the catalog, packs or owned set hasn't arrived yet (also while a usable target closes the sheet).
 * - [READY]: a locked target with its preview; Buy shows "The till opens soon" until STORY-01-06-03.
 * - [OFFLINE]: like READY, with "Needs a connection" (checked once, when the sheet opens).
 * - [UNLOCKED]: the server-mirrored entitlement arrived while the sheet was open: "It's yours.", then auto-return.
 * - [MISSING]: the target isn't in the catalog, or is retired and not owned.
 */
enum class UnlockPhase { LOADING, READY, OFFLINE, UNLOCKED, MISSING }

/**
 * What the sheet shows about the target. [itemType] null is a pack; [itemNames] lists a pack's items the catalog
 * knows, in pack order; [soundId] is set for a sound item (the "Hear it" button).
 */
data class UnlockPreview(
    val itemType: CosmeticType?,
    val name: String,
    val description: String?,
    val itemNames: List<String> = emptyList(),
    val soundId: String? = null,
)

data class UnlockSheetState(
    val phase: UnlockPhase = UnlockPhase.LOADING,
    val preview: UnlockPreview? = null,
)

sealed interface UnlockSheetAction {
    /** "Hear it" on a sound target. */
    data object PreviewSound : UnlockSheetAction
}

sealed interface UnlockSheetEvent {
    data class PlaySound(val soundId: String) : UnlockSheetEvent

    /** The target is usable now (server mirror only): the host closes the sheet and may select the item. */
    data class Unlocked(val target: UnlockTarget) : UnlockSheetEvent
}
