package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType

private val offer = UnlockSheetState(
    host = UnlockHost.STARTER,
    step = UnlockStep.Choosing,
    preview = UnlockPreview(
        id = "pack_starter",
        itemType = null,
        name = "Beginner's Gas Kit",
        description = "Everything a rookie needs to be asked to leave.",
        items = listOf(
            PackEntry("avatar_chef_chili", CosmeticType.AVATAR, "Chef Chili", isOwned = false),
            PackEntry("sound_startled_duck", CosmeticType.SOUND, "Startled Duck", isOwned = false),
            PackEntry("sound_drumroll", CosmeticType.SOUND, "Drumroll Finale", isOwned = false),
        ),
    ),
    buy = BuyOption.Price("$1.99"),
    savingPercent = 32,
)

@Composable
private fun Sheet(state: UnlockSheetState) = FartMapTheme {
    Surface { StarterPackContent(state, onAction = {}, onClose = {}) }
}

@Preview
@Composable
private fun StarterOfferPreview() = Sheet(offer)

@Preview
@Composable
private fun StarterNoSavingPreview() = Sheet(offer.copy(savingPercent = null))

@Preview
@Composable
private fun StarterBusyPreview() = Sheet(offer.copy(step = UnlockStep.Busy(UnlockPath.BUY)))

@Preview
@Composable
private fun StarterFailedPreview() = Sheet(offer.copy(note = UnlockNote.PURCHASE_FAILED))

@Preview
@Composable
private fun StarterOfflinePreview() = Sheet(offer.copy(isOffline = true))

@Preview
@Composable
private fun StarterUnlockingPreview() = Sheet(offer.copy(step = UnlockStep.Unlocking(UnlockPath.BUY)))

@Preview
@Composable
private fun StarterLatePreview() = Sheet(offer.copy(step = UnlockStep.Late(UnlockPath.BUY)))

@Preview
@Composable
private fun StarterBoughtPreview() = Sheet(offer.copy(step = UnlockStep.Unlocked(UnlockPath.BUY)))

@Preview
@Composable
private fun StarterGuestBoughtPreview() =
    Sheet(offer.copy(step = UnlockStep.Unlocked(UnlockPath.BUY), isGuest = true))
