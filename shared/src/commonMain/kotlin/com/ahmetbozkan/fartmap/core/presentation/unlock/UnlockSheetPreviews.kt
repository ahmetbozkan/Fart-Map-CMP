package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType

private val dragon =
    UnlockPreview("avatar_backdraft_dragon", CosmeticType.AVATAR, "Backdraft Dragon", "From the wrong end.")
private val foghorn =
    UnlockPreview("sound_foghorn", CosmeticType.SOUND, "Foghorn", "Ships three harbours away heard it.")
private val kit = UnlockPreview(
    id = "pack_starter",
    itemType = null,
    name = "Beginner's Gas Kit",
    description = "Everything a rookie needs to be asked to leave.",
    items = listOf(
        PackEntry("avatar_chef_chili", CosmeticType.AVATAR, "Chef Chili", isOwned = true),
        PackEntry("sound_startled_duck", CosmeticType.SOUND, "Startled Duck", isOwned = false),
    ),
)
private val ready = UnlockSheetState(
    host = UnlockHost.LOG,
    step = UnlockStep.Choosing,
    preview = dragon,
    buy = BuyOption.Price("$0.99"),
    ad = AdOption.Available,
    allAccessPrice = "$1.99",
)

@Composable
private fun Sheet(state: UnlockSheetState) = FartMapTheme {
    Surface { UnlockSheetContent(state, onAction = {}, onClose = {}) }
}

@Preview
@Composable
private fun LoadingPreview() = Sheet(UnlockSheetState(UnlockHost.LOG))

@Preview
@Composable
private fun AvatarPreview() = Sheet(ready)

@Preview
@Composable
private fun SoundWithoutPricePreview() = Sheet(ready.copy(preview = foghorn, buy = BuyOption.Loading))

@Preview
@Composable
private fun PackPartlyOwnedPreview() =
    Sheet(ready.copy(preview = kit, ad = AdOption.Hidden, buy = BuyOption.Price("$1.99")))

@Preview
@Composable
private fun BusyPreview() = Sheet(ready.copy(step = UnlockStep.Busy(UnlockPath.BUY)))

@Preview
@Composable
private fun UnlockingPreview() = Sheet(ready.copy(step = UnlockStep.Unlocking(UnlockPath.BUY)))

@Preview
@Composable
private fun GuestBoughtPreview() = Sheet(ready.copy(step = UnlockStep.Unlocked(UnlockPath.BUY), isGuest = true))

@Preview
@Composable
private fun StoreBoughtPreview() =
    Sheet(ready.copy(host = UnlockHost.STORE, step = UnlockStep.Unlocked(UnlockPath.BUY)))

@Preview
@Composable
private fun StoreUsablePreview() = Sheet(ready.copy(host = UnlockHost.STORE, step = UnlockStep.Usable, isWorn = true))

@Preview
@Composable
private fun StoreAdPreview() = Sheet(
    ready.copy(
        host = UnlockHost.STORE,
        step = UnlockStep.Unlocked(UnlockPath.AD, ClockTime("09:41", isTomorrow = true)),
    ),
)

@Preview
@Composable
private fun AdLimitPreview() =
    Sheet(ready.copy(ad = AdOption.LimitReached(cap = 3, ClockTime("18:40", isTomorrow = false))))

@Preview
@Composable
private fun FailedPreview() = Sheet(ready.copy(note = UnlockNote.PURCHASE_FAILED))

@Preview
@Composable
private fun LatePreview() = Sheet(ready.copy(step = UnlockStep.Late(UnlockPath.BUY)))

@Preview
@Composable
private fun PaymentPendingPreview() = Sheet(ready.copy(step = UnlockStep.PaymentPending))

@Preview
@Composable
private fun AlreadyOwnedPreview() = Sheet(ready.copy(step = UnlockStep.AlreadyOwned))

@Preview
@Composable
private fun RestoreLatePreview() = Sheet(ready.copy(step = UnlockStep.RestoreLate))

@Preview
@Composable
private fun NoPricePreview() = Sheet(ready.copy(buy = BuyOption.Unavailable))

@Preview
@Composable
private fun OfflinePreview() = Sheet(ready.copy(isOffline = true, buy = BuyOption.Loading))

@Preview
@Composable
private fun MissingPreview() = Sheet(UnlockSheetState(UnlockHost.STORE, step = UnlockStep.Missing))
