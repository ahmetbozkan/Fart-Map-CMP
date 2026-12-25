package com.ahmetbozkan.fartmap.core.presentation.unlock

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget

/**
 * Where the sheet was opened from (`20-store/screens/unlock-sheet.md` decision 6). [LOG] and [PROFILE] return by
 * themselves after an unlock; [STORE] stays and offers "Wear it" / "Log with it". [PROFILE] has no ad option: an ad
 * pays for one fart, never for a profile avatar. [STARTER] is the one-time starter pack offer over the map
 * (`starter-pack.md`): it stays after buying to offer the pack's avatar, and never shows an ad or all-access.
 * [SETTINGS] only opens the all-access page, never this sheet.
 */
enum class UnlockHost { LOG, STORE, PROFILE, STARTER, SETTINGS }

/** The two ways to unlock: [BUY] is forever, [AD] is good for one fart. */
enum class UnlockPath { BUY, AD }

/** Where the unlock sheet stands. Only the server's entitlement or token leads to [Unlocked]. */
sealed interface UnlockStep {
    /** The catalog, packs or owned set hasn't arrived yet (also while a usable target closes the sheet). */
    data object Loading : UnlockStep

    /** Not in the catalog, or retired and not owned. */
    data object Missing : UnlockStep

    data object Choosing : UnlockStep

    /** Free, owned or included when the Store opened it: nothing to unlock, only to wear or log. */
    data object Usable : UnlockStep

    /** The store's sheet or the ad is up (or about to be). Nothing else can start, and nothing closes by itself. */
    data class Busy(val path: UnlockPath) : UnlockStep

    /** Paid or watched; waiting for the server. */
    data class Unlocking(val path: UnlockPath) : UnlockStep

    /** The server is late. It still unlocks by itself; never offer to pay again. */
    data class Late(val path: UnlockPath) : UnlockStep

    data object PaymentPending : UnlockStep

    /** This store account bought it before; restoring moves its purchases here, so only on a tap. */
    data object AlreadyOwned : UnlockStep

    /** Restored after [AlreadyOwned]; waiting for the server. Nothing was charged, so nothing here says "paid". */
    data object Restoring : UnlockStep

    /** Restored, but this target didn't come with it (yet). */
    data object RestoreLate : UnlockStep

    /** [until] is when an ad's unlock runs out; null for a purchase. */
    data class Unlocked(val path: UnlockPath, val until: ClockTime? = null) : UnlockStep
}

/** A wall-clock time to show, e.g. "18:40", today or tomorrow. */
data class ClockTime(val text: String, val isTomorrow: Boolean)

/** One short line about what just went wrong. */
enum class UnlockNote {
    PURCHASE_FAILED,
    AD_FAILED,
    NO_AD,
    ADS_NOT_ALLOWED,
    RESTORE_FAILED,
    LINK_FAILED,
    LINK_CONFLICT,
    WEAR_FAILED,
}

/** What "Buy" can show. The price is always the store's own text, never a made-up one. */
sealed interface BuyOption {
    data object Loading : BuyOption

    data class Price(val text: String) : BuyOption

    data object Unavailable : BuyOption
}

sealed interface AdOption {
    /** Packs, the profile, items ads don't unlock, ads switched off, or a build without ads. */
    data object Hidden : AdOption

    data object Available : AdOption

    /** All [cap] ads of the last 24 hours are used; the next one can be earned at [next]. */
    data class LimitReached(val cap: Int, val next: ClockTime) : AdOption
}

/** What the sheet shows about the target. [itemType] null is a pack; [items] lists what the catalog knows of it. */
data class UnlockPreview(
    val id: String,
    val itemType: CosmeticType?,
    val name: String,
    val description: String?,
    val items: List<PackEntry> = emptyList(),
) {
    val ownedCount: Int get() = items.count { it.isOwned }

    /** The pack's avatar, to wear right after buying it. */
    val packAvatar: PackEntry? get() = items.firstOrNull { it.type == CosmeticType.AVATAR }
}

/** [isOwned]: the user may use it; [isIncluded]: only while all-access runs. */
data class PackEntry(
    val id: String,
    val type: CosmeticType,
    val name: String,
    val isOwned: Boolean,
    val isIncluded: Boolean = false,
)

data class UnlockSheetState(
    val host: UnlockHost,
    val step: UnlockStep = UnlockStep.Loading,
    val preview: UnlockPreview? = null,
    val buy: BuyOption = BuyOption.Loading,
    /** What the pack costs less than its items one by one; [UnlockHost.STARTER] only, null hides it. */
    val savingPercent: Int? = null,
    val ad: AdOption = AdOption.Hidden,
    val note: UnlockNote? = null,
    val isOffline: Boolean = false,
    val isGuest: Boolean = false,
    val isRestoring: Boolean = false,
    val isLinking: Boolean = false,
    /** The avatar is on the user's profile. */
    val isWorn: Boolean = false,
    /** What all-access costs a month, for the "get everything" line; null hides it. */
    val allAccessPrice: String? = null,
    /** The paywall is up over the sheet, which waits behind it. */
    val isPaywallOpen: Boolean = false,
)

sealed interface UnlockSheetAction {
    /** "Hear it" on a sound target. */
    data object PreviewSound : UnlockSheetAction

    /** "Hear it" on one of the pack's sounds. */
    data class PreviewPackSound(val soundId: String) : UnlockSheetAction
    data object Buy : UnlockSheetAction
    data object WatchAd : UnlockSheetAction

    /** "Or get everything". */
    data object OpenPaywall : UnlockSheetAction
    data object PaywallClosed : UnlockSheetAction
    data object Restore : UnlockSheetAction

    /** "Not now" on the restore question: back to the options. */
    data object DeclineRestore : UnlockSheetAction
    data object LinkAccount : UnlockSheetAction

    /** The avatar target, or in [UnlockHost.STARTER] the pack's avatar. */
    data object WearIt : UnlockSheetAction
    data object LogWithIt : UnlockSheetAction

    /** "Done" after a purchase. */
    data object Done : UnlockSheetAction
}

sealed interface UnlockSheetEvent {
    data class PlaySound(val soundId: String) : UnlockSheetEvent

    /** The target is usable now (server only): the host closes the sheet and may select the item. */
    data class Unlocked(val target: UnlockTarget) : UnlockSheetEvent

    /** "Log with it": the host closes the sheet and opens the log sheet with [pick]. */
    data class LogWith(val pick: CosmeticPick) : UnlockSheetEvent
}
