package com.ahmetbozkan.fartmap.feature.wardrobe.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.WardrobeEntry
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.WardrobePackEntry

/**
 * The Wardrobe (MON-01): every avatar, sound and pack with Free / Owned / Locked. [loading] stays true until the
 * catalog and the owned set have both arrived; packs may arrive later ([packsLoaded] false until then, so the "no
 * packs" note never shows while they load). [offline] is checked once, at open (the rows come from the Firestore cache).
 */
data class WardrobeState(
    val loading: Boolean = true,
    val offline: Boolean = false,
    val packsLoaded: Boolean = false,
    val avatars: List<WardrobeEntry> = emptyList(),
    val sounds: List<WardrobeEntry> = emptyList(),
    val packs: List<WardrobePackEntry> = emptyList(),
)

sealed interface WardrobeAction {
    /** A row was tapped: a locked one opens the unlock sheet, a usable one does nothing (no equipping here). */
    data class EntryTapped(val target: UnlockTarget) : WardrobeAction

    /** "Hear it" on a sound row, locked or not. */
    data class PreviewSound(val soundId: String) : WardrobeAction

    data object Back : WardrobeAction
}

sealed interface WardrobeEvent {
    data class OpenUnlock(val target: UnlockTarget) : WardrobeEvent

    data class PlaySound(val soundId: String) : WardrobeEvent

    data object Close : WardrobeEvent
}
